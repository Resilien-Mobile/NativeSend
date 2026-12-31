package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.TransferNetworkSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 根据界面可见性、权限和持久化偏好协调进程级接收监听器与前台服务。
 *
 * @property transferGateway 提供接收监听器、附近设备、传输事件及领域错误的传输适配接口。
 * @property settingPreferencesRepository 提供当前偏好、读取错误及服务启用开关原子更新的设置仓储。
 * @property foregroundServiceGateway 根据当前 Android 权限启动或停止持续接收服务的运行环境适配接口。
 * @property notificationGateway 文件成功保存后按当前偏好发布系统接收通知的适配接口。
 * @property fileGateway 初始化时清理过期共享缓存的文件适配接口。
 * @property applicationScope 与进程同寿命的协程作用域，承载错误转发、接收通知和运行策略订阅。
 * @property incomingTransferNotificationCoordinator 在界面隐藏时显示接收审批通知，并随审批和界面回流清除通知。
 */
@Singleton
class TransferRuntimeCoordinator @Inject constructor(
    private val transferGateway: TransferGateway,
    private val settingPreferencesRepository: SettingPreferencesRepository,
    private val foregroundServiceGateway: ForegroundServiceGateway,
    private val notificationGateway: NotificationGateway,
    private val fileGateway: FileGateway,
    @ApplicationScope private val applicationScope: CoroutineScope,
    private val incomingTransferNotificationCoordinator: IncomingTransferNotificationCoordinator,
) {

    // 生命周期与重算触发
    private val hasInitializedRuntime = AtomicBoolean(false)
    private val applicationVisibilityState = MutableStateFlow(false)
    private val localNetworkPermissionState = MutableStateFlow(foregroundServiceGateway.hasNetworkPermission())
    val hasLocalNetworkPermission = localNetworkPermissionState.asStateFlow()
    private val runtimeReconciliationRevision = MutableStateFlow(0L)
    private val mutableIsCoreRestarting = MutableStateFlow(false)
    val isCoreRestarting = mutableIsCoreRestarting.asStateFlow()

    // 前台服务与监听器状态
    private val mutableForegroundServiceRunningState = MutableStateFlow(false)
    val foregroundServiceRunningState = mutableForegroundServiceRunningState.asStateFlow()
    private var isForegroundServiceStartRequested = false
    private var activeTransferNetworkSettings: TransferNetworkSettings? = null

    // 独立领域错误事件
    private val pendingRuntimeErrors = Channel<NativeSendError>(capacity = Channel.UNLIMITED)
    val runtimeErrorEvents = pendingRuntimeErrors.receiveAsFlow()

    // 前台接收完成事件，与系统通知共用单一底层事件消费者
    private val mutableForegroundReceivedFiles = MutableSharedFlow<TransferRecord>(extraBufferCapacity = 64)

    /** 仅广播界面可见时提交成功的文件；不回放后台接收事件，也不分流底层通知队列。 */
    val foregroundReceivedFiles = mutableForegroundReceivedFiles.asSharedFlow()

    // 初始化与外部生命周期输入

    /** 仅执行一次后台订阅注册，并清理过期共享缓存。 */
    fun initializeTransferRuntime() {

        if (!hasInitializedRuntime.compareAndSet(
                false,
                true,
            )
        ) {

            return

        }
        cleanupExpiredSharedContent()
        forwardRuntimeErrors(sourceErrorEvents = transferGateway.observeErrors())
        forwardRuntimeErrors(sourceErrorEvents = settingPreferencesRepository.observeErrors())
        observeReceivedFilesForUserFeedback()
        forwardRuntimeErrors(
            sourceErrorEvents = incomingTransferNotificationCoordinator.observeIncomingTransferNotifications(
                applicationVisibilityState = applicationVisibilityState,
                foregroundServiceRunningState = mutableForegroundServiceRunningState,
            ),
        )
        observeRuntimeLifecycleRequests()

    }

    /**
     * 同步宿主界面可见性，驱动普通接收监听器的启动或停止。
     *
     * @param isApplicationVisible 宿主界面当前是否可见；变更会触发运行策略重算，并限制前台服务首次启动时机。
     */
    fun syncApplicationVisibility(
        isApplicationVisible: Boolean
    ) {

        applicationVisibilityState.value = isApplicationVisible

    }

    /**
     * 以平台当前授权刷新监听策略，避免界面与服务分别保存授权副本。
     *
     * @return 本次查询是否允许使用局域网。授权丢失时协调器停止监听与前台服务。
     */
    fun syncLocalNetworkPermission(): Boolean {

        val isGranted = foregroundServiceGateway.hasNetworkPermission()
        localNetworkPermissionState.value = isGranted
        return isGranted

    }

    /**
     * 同步 Android 前台服务实际运行状态，与用户保存的启用偏好分开记录。
     *
     * @param isForegroundServiceRunning 服务成功注册前台通知后为 true，销毁后为 false；用于判断应用隐藏后是否维持监听。
     */
    fun syncForegroundServiceRunningState(
        isForegroundServiceRunning: Boolean
    ) {

        mutableForegroundServiceRunningState.value = isForegroundServiceRunning

    }

    /** 触发运行状态重算，并要求传输层重新发现附近设备。 */
    fun refreshNearbyPeers() {

        runtimeReconciliationRevision.update {

            it + 1

        }
        transferGateway.refresh()

    }

    /**
     * 在原有生命周期队列中申请一次强制重启，同时到达的请求等待同一轮完成。
     * 只触发策略重算，不在页面协程中直接操作监听器，也不改变前台接收偏好。
     *
     * 示例 `transferRuntimeCoordinator.restartTransferCore()`
     */
    suspend fun restartTransferCore() {

        if (mutableIsCoreRestarting.compareAndSet(expect = false, update = true)) {

            runtimeReconciliationRevision.update { revision -> revision + 1 }

        }
        isCoreRestarting.first { isRestarting -> !isRestarting }

    }

    // 错误转发与前台服务失败恢复

    /**
     * 将通知操作等平台入口产生的领域错误加入运行时队列，等待界面主动收集并确认。
     *
     * @param error 已包装并保留原始原因的领域错误，不放入页面或传输状态对象。
     */
    fun reportRuntimeError(
        error: NativeSendError,
    ) {

        // 进程级无界队列不主动关闭，调用线程可以直接按顺序提交错误。
        pendingRuntimeErrors.trySend(element = error)

    }

    /**
     * 前台服务失败时撤销持久化启用状态，并将原始或合并后的领域错误上报。
     *
     * @param failure 已包装并保留原始原因的服务领域错误；撤销偏好也失败时会合并两次失败说明后排入错误队列。
     */
    fun reportForegroundServiceFailure(
        failure: RuntimeError
    ) {

        applicationScope.launch {

            var reportedFailure = failure
            settingPreferencesRepository
                .syncSettings {

                    Ok(value = it.copy(isForegroundServiceEnabled = false))

                }
                .onErr { error ->

                    reportedFailure = failure.copy(
                        message = "${failure.message}\n${error.message}",
                        cause = failure.cause ?: error.cause,
                    )

                }
            pendingRuntimeErrors.send(element = reportedFailure)

        }

    }

    /**
     * 将传输或设置读取的领域错误转发到界面订阅前也能保留的队列。
     *
     * @param sourceErrorEvents 传输层或设置仓储提供的错误流；每次调用都会在进程作用域启动独立订阅。
     */
    private fun forwardRuntimeErrors(
        sourceErrorEvents: Flow<NativeSendError>
    ) {

        applicationScope.launch {

            sourceErrorEvents.collect { error ->

                pendingRuntimeErrors.send(element = error)

            }

        }

    }

    // 共享缓存清理与接收完成通知

    /** 在进程作用域清理共享缓存，将清理失败交给全局错误通道。 */
    private fun cleanupExpiredSharedContent() {

        applicationScope.launch {

            fileGateway
                .cleanupExpiredSharedFiles()
                .onErr { error ->

                    pendingRuntimeErrors.send(element = error)

                }

        }

    }

    /** 以单一消费者处理保存完成事件，向可见界面广播并按偏好发布接收完成通知。 */
    private fun observeReceivedFilesForUserFeedback() {

        applicationScope.launch {

            transferGateway
                .observeReceivedFiles()
                .collect { receivedFile ->

                    if (applicationVisibilityState.value) {

                        mutableForegroundReceivedFiles.emit(value = receivedFile)

                    }
                    if (settingPreferencesRepository
                            .observeSettings()
                            .first()
                            .isReceiveNotificationEnabled) {

                        notificationGateway
                            .postReceivedFileNotification(record = receivedFile)
                            .onErr { error ->

                                pendingRuntimeErrors.send(element = error)

                            }

                    }

                }

        }

    }

    // 运行条件合并与接收策略协调

    /** 合并配置和生命周期快照，在任一输入变化时重新协调监听器与服务。 */
    private fun observeRuntimeLifecycleRequests() {

        applicationScope.launch {

            combine(
                settingPreferencesRepository.observeSettings(),
                applicationVisibilityState,
                localNetworkPermissionState,
                mutableForegroundServiceRunningState,
            ) { appSettings,
                isApplicationVisible,
                hasLocalNetworkPermission,
                isForegroundServiceRunning ->

                TransferRuntimeRequest(
                    appSettings = appSettings,
                    isApplicationVisible = isApplicationVisible,
                    hasLocalNetworkPermission = hasLocalNetworkPermission,
                    isForegroundServiceRunning = isForegroundServiceRunning,
                )

            }
                .combine(runtimeReconciliationRevision) { transferRuntimeRequest, _ ->

                    transferRuntimeRequest

                }
                .collect { transferRuntimeRequest ->

                    // 与端口变更、权限回流共用唯一消费者，避免两条路径同时关闭或启动监听器。
                    val shouldRestartCore = isCoreRestarting.value
                    try {

                        syncTransferRuntimeWithLifecycle(
                            transferRuntimeRequest = transferRuntimeRequest,
                            shouldRestartCore = shouldRestartCore,
                        )

                    } finally {

                        if (shouldRestartCore) mutableIsCoreRestarting.value = false

                    }

                }

        }

    }

    /**
     * 根据一次完整快照同步接收配置、前台服务及监听器，避免页面各自持有服务生命周期。
     *
     * @param shouldRestartCore 当前轮次是否包含用户确认的强制重启。
     * @param transferRuntimeRequest 同一轮合并得到的完整运行条件，包含网络配置、权限、服务偏好与可见性。
     */
    private suspend fun syncTransferRuntimeWithLifecycle(
        transferRuntimeRequest: TransferRuntimeRequest,
        shouldRestartCore: Boolean,
    ) {

        val appSettings = transferRuntimeRequest.appSettings
        if (transferRuntimeRequest.isForegroundServiceRunning) isForegroundServiceStartRequested = false

        // 端口或直连偏好改变时先释放旧连接，再按当前权限和生命周期决定是否重新监听。
        if (activeTransferNetworkSettings != null &&
            activeTransferNetworkSettings != appSettings.transferNetworkSettings
        ) {

            stopTransferListener()

        }
        transferGateway.syncSettings(settings = appSettings)
        if (!transferRuntimeRequest.hasLocalNetworkPermission) {

            stopForegroundServiceIfRequested(
                isForegroundServiceRunning = transferRuntimeRequest.isForegroundServiceRunning,
            )
            stopTransferListener()
            return

        }
        syncForegroundServiceWithPreferences(transferRuntimeRequest = transferRuntimeRequest)
        val shouldRunTransferListener = transferRuntimeRequest.isApplicationVisible ||
            (appSettings.isForegroundServiceEnabled &&
                (transferRuntimeRequest.isForegroundServiceRunning || isForegroundServiceStartRequested))
        if (shouldRunTransferListener) {

            startTransferListener(
                appSettings = appSettings,
                shouldRestartCore = shouldRestartCore,
            )

        } else {

            stopTransferListener()

        }

    }

    // 前台服务启动与停止

    /**
     * 按持久化偏好申请或停止前台服务；启动申请仅允许由可见界面发起。
     *
     * @param transferRuntimeRequest 当前配置、界面可见性与服务实际状态；用于避免重复提交启动并停止已撤销启用的服务。
     */
    private suspend fun syncForegroundServiceWithPreferences(
        transferRuntimeRequest: TransferRuntimeRequest
    ) {

        if (transferRuntimeRequest.appSettings.isForegroundServiceEnabled) {

            if (transferRuntimeRequest.isApplicationVisible && !isForegroundServiceStartRequested &&
                !transferRuntimeRequest.isForegroundServiceRunning
            ) {

                foregroundServiceGateway
                    .startForegroundService()
                    .onOk {

                        isForegroundServiceStartRequested = true

                    }
                    .onErr { error ->

                        reportForegroundServiceFailure(failure = error)

                    }

            }

        } else {

            stopForegroundServiceIfRequested(
                isForegroundServiceRunning = transferRuntimeRequest.isForegroundServiceRunning,
            )

        }

    }

    /**
     * 关闭已经请求启动或实际运行的前台服务，并上报关闭失败。
     *
     * @param isForegroundServiceRunning 系统回报的服务实际状态；与本地启动申请标记共同决定是否提交停止请求。
     */
    private suspend fun stopForegroundServiceIfRequested(
        isForegroundServiceRunning: Boolean
    ) {

        if (isForegroundServiceStartRequested || isForegroundServiceRunning) {

            foregroundServiceGateway
                .stopForegroundService()
                .onErr { error ->

                    pendingRuntimeErrors.send(element = error)

                }

        }
        isForegroundServiceStartRequested = false

    }

    // 接收监听器启动与停止

    /**
     * 启动接收监听器，记录成功启动的网络配置，并将失败交给全局错误队列。
     *
     * @param shouldRestartCore 强制释放已经运行的核心，再按本轮配置启动。
     * @param appSettings 本轮监听使用的完整偏好，仅在底层确认运行后记录监听端口与直连偏好。
     */
    private suspend fun startTransferListener(
        appSettings: AppSettings,
        shouldRestartCore: Boolean,
    ) {

        transferGateway
            .start(
                settings = appSettings,
                shouldRestartCore = shouldRestartCore,
            )
            .onOk {

                activeTransferNetworkSettings = appSettings.transferNetworkSettings.takeIf {

                    transferGateway
                        .observeTransferState()
                        .value
                        .isRunning

                }

            }
            .onErr { error ->

                activeTransferNetworkSettings = null
                pendingRuntimeErrors.send(element = error)

            }

    }

    /** 关闭接收监听器并清除已启动的网络配置。 */
    private fun stopTransferListener() {

        transferGateway.stop()
        activeTransferNetworkSettings = null

    }

}
