package com.baidaidai.nativesend.application.runtime

import android.util.Log
import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Application policy and the sole owner of the process-wide listener lifecycle. */
@Singleton
class TransferRuntimeCoordinator @Inject constructor(
    private val transferGateway: TransferGateway,
    private val settingPreferencesRepository: SettingPreferencesRepository,
    private val foregroundServiceGateway: ForegroundServiceGateway,
    private val notificationGateway: NotificationGateway,
    private val fileGateway: FileGateway,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {
    private val isInitialized = AtomicBoolean(false)
    private val isUiVisible = MutableStateFlow(false)
    private val hasNetworkPermission = MutableStateFlow(foregroundServiceGateway.hasNetworkPermission())
    private val runtimeRevision = MutableStateFlow(0L)
    private val isForegroundRunning = MutableStateFlow(false)
    val foregroundServiceState = isForegroundRunning.asStateFlow()
    private val runtimeError = Channel<NativeSendError>(capacity = Channel.UNLIMITED)
    val error = runtimeError.receiveAsFlow()
    private var isForegroundRequested = false
    private var listenerPort: Int? = null

    private data class RuntimeRequest(
        val settings: AppSettings,
        val isVisible: Boolean,
        val hasNetworkPermission: Boolean,
        val isForegroundRunning: Boolean,
    )

    fun initialize() {
        if (!isInitialized.compareAndSet(
                false,
                true,
            )
        ) {
            return
        }
        applicationScope.launch {
            fileGateway.cleanupExpiredSharedFiles().onErr { error ->
                runtimeError.send(element = error)
            }
        }
        applicationScope.launch {
            transferGateway.observeErrors().collect { error ->
                runtimeError.send(element = error)
            }
        }
        applicationScope.launch {
            settingPreferencesRepository.observeErrors().collect { error ->
                runtimeError.send(element = error)
            }
        }
        applicationScope.launch {
            transferGateway.observeReceivedFiles().collect { record ->
                if (settingPreferencesRepository.observeSettings().first().isReceiveNotificationEnabled) {
                    catchingResult(
                        mapError = { error ->
                            RuntimeError(
                                message = "接收完成通知发送失败",
                                cause = error,
                            )
                        },
                    ) {
                        notificationGateway.postReceivedFileNotification(record = record)
                    }.onErr { error ->
                        Log.w("NativeSend", error.message, error.cause)
                    }
                }
            }
        }
        applicationScope.launch {
            combine(
                settingPreferencesRepository.observeSettings(),
                isUiVisible,
                hasNetworkPermission,
                isForegroundRunning,
                ::RuntimeRequest,
            ).combine(runtimeRevision) { request, _ -> request }
                .collect(::reconcileRuntime)
        }
    }

    fun syncUiVisibility(isVisible: Boolean) {
        isUiVisible.value = isVisible
    }

    fun syncNetworkPermission(isGranted: Boolean) {
        hasNetworkPermission.value = isGranted
    }

    fun syncForegroundServiceState(isRunning: Boolean) {
        isForegroundRunning.value = isRunning
    }

    fun refresh() {
        runtimeRevision.update { it + 1 }
        transferGateway.refresh()
    }

    fun reportForegroundServiceFailure(failure: RuntimeError) {
        applicationScope.launch {
            var reportedFailure = failure
            settingPreferencesRepository.syncSettings {
                Ok(value = it.copy(isForegroundServiceEnabled = false))
            }.onErr { error ->
                reportedFailure = failure.copy(
                    message = "${failure.message}\n${error.message}",
                    cause = failure.cause ?: error.cause,
                )
            }
            runtimeError.send(element = reportedFailure)
        }
    }

    private suspend fun reconcileRuntime(request: RuntimeRequest) {
        val settings = request.settings
        if (request.isForegroundRunning) isForegroundRequested = false
        if (transferGateway.observeTransferState().value.isRunning && listenerPort != settings.port) {
            transferGateway.stop()
        }
        transferGateway.syncSettings(settings = settings)
        if (!request.hasNetworkPermission) {
            if (isForegroundRequested ||
                request.isForegroundRunning
            ) {
                foregroundServiceGateway.stopForegroundService().onErr { error ->
                    runtimeError.send(element = error)
                }
            }
            isForegroundRequested = false
            transferGateway.stop()
            listenerPort = null
            return
        }
        if (settings.isForegroundServiceEnabled) {
            if (request.isVisible && !isForegroundRequested && !request.isForegroundRunning) {
                foregroundServiceGateway.startForegroundService()
                    .onOk { isForegroundRequested = true }
                    .onErr { error -> reportForegroundServiceFailure(failure = error) }
            }
        } else {
            if (isForegroundRequested ||
                request.isForegroundRunning
            ) {
                foregroundServiceGateway.stopForegroundService().onErr { error ->
                    runtimeError.send(element = error)
                }
            }
            isForegroundRequested = false
        }
        val shouldRun = request.isVisible || (settings.isForegroundServiceEnabled && request.isForegroundRunning)
        if (shouldRun) {
            transferGateway.start(settings = settings)
                .onOk { listenerPort = settings.port.takeIf { transferGateway.observeTransferState().value.isRunning } }
                .onErr { error ->
                    listenerPort = null
                    runtimeError.send(element = error)
                }
        } else {
            transferGateway.stop()
            listenerPort = null
        }
    }
}
