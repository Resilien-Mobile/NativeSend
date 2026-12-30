package com.baidaidai.nativesend.service.receiver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.baidaidai.nativesend.application.runtime.HasNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.ReportForegroundServiceFailureUseCase
import com.baidaidai.nativesend.application.runtime.SyncForegroundServiceStateUseCase
import com.baidaidai.nativesend.application.runtime.SyncNetworkPermissionUseCase
import com.baidaidai.nativesend.application.setting.GetSettingsUseCase
import com.baidaidai.nativesend.application.setting.SetForegroundServiceEnabledUseCase
import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.core.notification.TRANSFER_SERVICE_NOTIFICATION_ID
import com.baidaidai.nativesend.core.notification.TransferServiceNotificationHost
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.service.R
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import com.github.michaelbull.result.runCatching
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val FOREGROUND_SERVICE_NOTIFICATION_CHANNEL_ID = "local_transfer"
private const val STOP_TRANSFER_SERVICE_ACTION = "com.baidaidai.nativesend.STOP_SERVER"

/** 提供 Android 前台服务入口和持续通知；接收监听器的实际生命周期由应用层协调。 */
@AndroidEntryPoint
class TransferService : Service() {

    // 前台服务与运行策略
    @Inject lateinit var syncForegroundServiceStateUseCase: SyncForegroundServiceStateUseCase
    @Inject lateinit var syncNetworkPermissionUseCase: SyncNetworkPermissionUseCase
    @Inject lateinit var getSettingsUseCase: GetSettingsUseCase
    @Inject lateinit var setForegroundServiceEnabledUseCase: SetForegroundServiceEnabledUseCase
    @Inject lateinit var hasNetworkPermissionUseCase: HasNetworkPermissionUseCase
    @Inject lateinit var reportForegroundServiceFailureUseCase: ReportForegroundServiceFailureUseCase

    // 传输进度、通知关联与服务内协程
    @Inject lateinit var observeTransferStateUseCase: ObserveTransferStateUseCase
    @Inject lateinit var transferServiceNotificationHost: TransferServiceNotificationHost
    private val foregroundServiceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serviceLifecycleJob: Job? = null
    private var isServiceStopping = false

    // Android 服务生命周期

    /** 立即注册前台通知；启动成功后订阅传输进度，失败则报告领域错误并退出。 */
    override fun onCreate() {

        super.onCreate()
        startForegroundServiceNotification()
            .onOk {

                observeTransferProgressNotifications()

            }
            .onErr { failure ->

                stopServiceAfterFailure(failure = failure)

            }

    }

    /**
     * 处理系统恢复或通知停止操作，并按偏好与权限决定是否继续保留服务。
     *
     * @param intent 启动指令或系统恢复时的空值；包含停止 action 时关闭持久化开关并结束服务。
     * @param flags Android 提供的重投递与重试标记；本实现不据此改变接收策略。
     * @param startId Android 为本次启动分配的标识；本实现按整个服务实例统一停止，不单独确认某次启动。
     * @return 正在停止时返回 START_NOT_STICKY；其余情况返回 START_STICKY，恢复后仍重新校验偏好与权限。
     */
    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {

        if (intent?.action == STOP_TRANSFER_SERVICE_ACTION) {

            stopTransferServiceFromNotification()
            return START_NOT_STICKY

        }
        if (isServiceStopping) return START_NOT_STICKY
        if (serviceLifecycleJob?.isActive != true) {

            syncForegroundServicePrerequisites()

        }
        return START_STICKY

    }

    /** 清理服务内协程和持续通知，并向应用层同步服务已经停止。 */
    override fun onDestroy() {

        transferServiceNotificationHost.detachForegroundService(service = this)
        foregroundServiceScope.cancel()
        ServiceCompat.stopForeground(
            this,
            ServiceCompat.STOP_FOREGROUND_REMOVE,
        )
        syncForegroundServiceStateUseCase(isRunning = false)
        super.onDestroy()

    }

    /**
     * 此服务通过启动指令使用，不向其他组件提供绑定接口。
     *
     * @param intent 系统传入的绑定请求；本服务不处理其中内容，也不向调用方提供 Binder。
     * @return 始终返回 null，表示不支持绑定式服务访问。
     */
    override fun onBind(
        intent: Intent?
    ): IBinder? = null

    // 运行前提校验与服务停止

    /** 检查当前启用偏好和本地网络权限，撤销条件不满足的系统重启实例。 */
    private fun syncForegroundServicePrerequisites() {

        serviceLifecycleJob = foregroundServiceScope.launch {

            val appSettings = getSettingsUseCase()
            if (!appSettings.isForegroundServiceEnabled || !hasNetworkPermissionUseCase()) {

                stopSelf()

            } else {

                syncNetworkPermissionUseCase(isGranted = true)

            }

        }

    }

    /** 通知按钮触发时先关闭持久化启用偏好，再结束服务，失败仍通过领域通道上报。 */
    private fun stopTransferServiceFromNotification() {

        isServiceStopping = true
        serviceLifecycleJob?.cancel()
        serviceLifecycleJob = foregroundServiceScope.launch {

            setForegroundServiceEnabledUseCase(isEnabled = false)
                .onErr { settingError ->

                    reportForegroundServiceFailureUseCase(
                        failure = RuntimeError(
                            message = "无法停止前台服务：${settingError.message}",
                            cause = settingError.cause,
                        ),
                    )

                }
            stopSelf()

        }

    }

    /**
     * 服务失败后停止当前实例，并让应用层撤销启用偏好、向界面转发原领域错误。
     *
     * @param failure 服务启动或持续通知更新失败的领域错误；将原错误交给协调器撤销偏好并进入全局错误队列。
     */
    private fun stopServiceAfterFailure(
        failure: RuntimeError
    ) {

        isServiceStopping = true
        reportForegroundServiceFailureUseCase(failure = failure)
        stopSelf()

    }

    // 传输进度订阅与通知文案

    /** 观察传输状态并对活动传输的通知更新限流，避免频繁触发系统通知 API。 */
    private fun observeTransferProgressNotifications() {

        foregroundServiceScope.launch {

            var lastNotificationMessage: String? = null
            var lastNotificationElapsedTime = 0L
            observeTransferStateUseCase()
                .collect { transferState ->

                    val statusMessage = createTransferProgressMessage(transferState = transferState)
                    val hasActiveTransfers = transferState.transfers.any {

                        it.status == TransferStatus.Transferring

                    }
                    val currentElapsedTime = android.os.SystemClock.elapsedRealtime()
                    if (statusMessage != lastNotificationMessage &&
                        (!hasActiveTransfers || currentElapsedTime - lastNotificationElapsedTime >= 1_000)
                    ) {

                        updateForegroundServiceNotification(statusMessage = statusMessage)
                            .onOk {

                                lastNotificationMessage = statusMessage
                                lastNotificationElapsedTime = currentElapsedTime

                            }
                            .onErr { failure ->

                                stopServiceAfterFailure(failure = failure)

                            }

                    }

                }

        }

    }

    /**
     * 根据活动文件进度、接收端状态和本机地址生成持续通知文案。
     *
     * @param transferState 最新传输快照；优先展示活动文件数量和已传字节，否则展示接收监听器及本机地址。
     * @return 适合持续通知展示的待审批、传输或监听状态说明，不暗示前台服务会自动接受。
     */
    private fun createTransferProgressMessage(
        transferState: TransferState
    ): String {

        val activeTransfers = transferState.transfers.filter {

            it.status == TransferStatus.Transferring

        }
        val incomingRequest = transferState.incoming
        return when {

            incomingRequest != null -> {

                "来自 ${incomingRequest.peer.alias} 的接收请求待确认"

            }
            activeTransfers.isNotEmpty() -> {

                "正在传输 ${activeTransfers.size} 个文件 · ${activeTransfers.sumOf { it.transferredBytes } / 1024} KB"

            }
            transferState.isRunning -> {

                "局域网接收监听中 · ${transferState.localIp}"

            }
            else -> {

                "接收服务正在启动"

            }

        }

    }

    // 前台通知注册、构造与更新

    /**
     * 创建静默频道并调用 Android 前台服务 API，成功后同步服务实际运行状态。
     *
     * @return 前台通知注册及实际运行状态同步的结果；系统调用失败时返回保留原始原因的运行时领域错误。
     */
    private fun startForegroundServiceNotification(): Result<Unit, RuntimeError> =
        runCatching {

            createForegroundServiceNotificationChannel()
            val serviceNotification = createForegroundServiceNotification(statusMessage = "接收服务正在启动")
            ServiceCompat.startForeground(
                this,
                TRANSFER_SERVICE_NOTIFICATION_ID,
                serviceNotification,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
            )
            transferServiceNotificationHost.attachForegroundService(
                service = this,
                serviceNotification = serviceNotification,
            )
            syncForegroundServiceStateUseCase(isRunning = true)

        }
            .mapError { error ->

                RuntimeError(
                    message = "前台服务启动失败：${error.localizedMessage ?: "请重新开启服务"}",
                    cause = error,
                )

            }

    /** 注册不响铃、不显示角标的持续接收服务通知频道。 */
    private fun createForegroundServiceNotificationChannel() {

        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(
                NotificationChannel(
                    FOREGROUND_SERVICE_NOTIFICATION_CHANNEL_ID,
                    "前台接收服务",
                    NotificationManager.IMPORTANCE_LOW,
                )
                    .apply {

                        description = "持续监听局域网接收请求，按用户的接收选择保存内容"
                        setShowBadge(false)

                    },
            )

    }

    /**
     * 构造打开应用、停止服务的系统入口，以及当前接收或传输状态通知。
     *
     * @param statusMessage 本次展示在正文及展开样式中的接收或传输状态说明。
     * @return 不响铃、带持续标记并包含应用入口和停止操作的前台服务通知；本方法只构造通知，不发布。
     */
    private fun createForegroundServiceNotification(
        statusMessage: String
    ): Notification {

        val openApplicationIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent()
                .setClassName(
                    packageName,
                    "$packageName.MainActivity",
                )
        val openApplicationPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openApplicationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopTransferServicePendingIntent = PendingIntent.getService(
            this,
            1,
            Intent(
                this,
                TransferService::class.java,
            )
                .setAction(STOP_TRANSFER_SERVICE_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat
            .Builder(
                this,
                FOREGROUND_SERVICE_NOTIFICATION_CHANNEL_ID,
            )
            .setSmallIcon(R.drawable.ic_service_notification)
            .setContentTitle("NativeSend · 前台接收服务")
            .setContentText(statusMessage)
            .setStyle(NotificationCompat
                .BigTextStyle()
                .bigText(statusMessage))
            .setContentIntent(openApplicationPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                0,
                "停止服务",
                stopTransferServicePendingIntent,
            )
            .build()

    }

    /**
     * 保存最新持续通知，审批期间不覆盖 CallStyle，将平台更新失败转换为运行时领域错误。
     *
     * @param statusMessage 本次通知展示的当前接收或传输状态；调用方负责过滤相同内容并限制更新频率。
     * @return 通知更新结果；平台通知 API 失败时返回运行时领域错误，供调用方停止服务并上报。
     */
    private fun updateForegroundServiceNotification(
        statusMessage: String
    ): Result<Unit, RuntimeError> =
        runCatching {

            transferServiceNotificationHost.updateServiceNotification(
                service = this,
                serviceNotification = createForegroundServiceNotification(statusMessage = statusMessage),
            )

        }
            .mapError { error ->

                RuntimeError(
                    message = "无法更新前台服务通知：${error.localizedMessage ?: "请重新开启服务"}",
                    cause = error,
                )

            }

}
