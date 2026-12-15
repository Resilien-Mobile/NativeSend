package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.domain.transfer.repository.TransferHistoryRepository
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Application policy and the sole owner of the process-wide listener lifecycle. */
@Singleton
class TransferRuntimeCoordinator @Inject constructor(
    private val transferGateway: TransferGateway,
    private val settingPreferencesRepository: SettingPreferencesRepository,
    private val transferHistoryRepository: TransferHistoryRepository,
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
    private val runtimeError = MutableStateFlow<String?>(null)
    val error = runtimeError.asStateFlow()
    private val clearedHistoryIds = MutableStateFlow<Set<String>>(emptySet())
    private var isForegroundRequested = false
    private var listenerPort: Int? = null
    private val historyMutex = Mutex()

    val history =
        combine(
            transferGateway.observeTransferState(),
            transferHistoryRepository.observeTransfers(),
            clearedHistoryIds,
        ) { transferState, saved, cleared ->
            (transferState.transfers + saved)
                .filterNot { it.id in cleared }
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt }
        }.stateIn(
            scope = applicationScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList(),
        )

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
        applicationScope.launch { fileGateway.cleanupExpiredSharedFiles() }
        applicationScope.launch {
            transferGateway.observeReceivedFiles().collect { record ->
                if (settingPreferencesRepository.observeSettings().first().isReceiveNotificationEnabled) {
                    runCatching {
                        notificationGateway.postReceivedFileNotification(record = record)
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
        applicationScope.launch {
            var lastSaved = emptyList<TransferRecord>()
            transferGateway.observeTransferState().collect { state ->
                val finished =
                    state.transfers.filterNot {
                        it.status == TransferStatus.Waiting || it.status == TransferStatus.Transferring
                    }
                if (finished != lastSaved && finished.isNotEmpty()) {
                    lastSaved = finished
                    historyMutex.withLock {
                        val previous = transferHistoryRepository.observeTransfers().first()
                        transferHistoryRepository.syncTransfers(
                            records =
                            (finished + previous)
                                .filterNot { it.id in clearedHistoryIds.value }
                                .distinctBy { it.id },
                        )
                    }
                }
            }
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

    fun dismissError() {
        runtimeError.value = null
        transferGateway.dismissError()
    }

    fun reportForegroundServiceFailure(error: Throwable) {
        runtimeError.value = "前台服务启动失败：${error.localizedMessage ?: "请重新开启服务"}"
        applicationScope.launch {
            settingPreferencesRepository.syncSettings { it.copy(isForegroundServiceEnabled = false) }
        }
    }

    suspend fun clearHistory() {
        historyMutex.withLock {
            val finishedIds =
                history.value
                    .filterNot {
                        it.status == TransferStatus.Waiting || it.status == TransferStatus.Transferring
                    }.map { it.id }
            clearedHistoryIds.update { it + finishedIds }
            transferHistoryRepository.syncTransfers(records = emptyList())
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
                foregroundServiceGateway.stopForegroundService()
            }
            isForegroundRequested = false
            transferGateway.stop()
            listenerPort = null
            return
        }
        if (settings.isForegroundServiceEnabled) {
            if (request.isVisible && !isForegroundRequested && !request.isForegroundRunning) {
                runCatching {
                    foregroundServiceGateway.startForegroundService()
                    isForegroundRequested = true
                }.onFailure(::reportForegroundServiceFailure)
            }
        } else {
            if (isForegroundRequested ||
                request.isForegroundRunning
            ) {
                foregroundServiceGateway.stopForegroundService()
            }
            isForegroundRequested = false
        }
        val shouldRun = request.isVisible || (settings.isForegroundServiceEnabled && request.isForegroundRunning)
        if (shouldRun) {
            transferGateway.start(settings = settings)
            listenerPort = settings.port.takeIf { transferGateway.observeTransferState().value.isRunning }
        } else {
            transferGateway.stop()
            listenerPort = null
        }
    }
}
