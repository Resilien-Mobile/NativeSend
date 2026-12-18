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
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.service.R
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

/** Android service entry point; listener ownership and persistent policy stay in application. */
@AndroidEntryPoint
class TransferService : Service() {
    @Inject lateinit var observeTransferStateUseCase: ObserveTransferStateUseCase

    @Inject lateinit var syncForegroundServiceStateUseCase: SyncForegroundServiceStateUseCase

    @Inject lateinit var syncNetworkPermissionUseCase: SyncNetworkPermissionUseCase

    @Inject lateinit var getSettingsUseCase: GetSettingsUseCase

    @Inject lateinit var setForegroundServiceEnabledUseCase: SetForegroundServiceEnabledUseCase

    @Inject lateinit var hasNetworkPermissionUseCase: HasNetworkPermissionUseCase

    @Inject lateinit var reportForegroundServiceFailureUseCase: ReportForegroundServiceFailureUseCase
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var starter: Job? = null
    private var isStopping = false

    override fun onCreate() {
        super.onCreate()
        try {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    "前台接收服务",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "持续运行局域网接收端，自动接收并保存文件"
                    setShowBadge(false)
                },
            )
            ServiceCompat.startForeground(
                this,
                ID,
                createNotification(message = "接收服务正在启动 · 收到文件后自动保存"),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
            )
            syncForegroundServiceStateUseCase(isRunning = true)
        } catch (error: Throwable) {
            isStopping = true
            reportForegroundServiceFailureUseCase(
                failure = RuntimeError(
                    message = "前台服务启动失败：${error.localizedMessage ?: "请重新开启服务"}",
                    cause = error,
                ),
            )
            stopSelf()
            return
        }
        serviceScope.launch {
            var lastText: String? = null
            var lastPostedAt = 0L
            observeTransferStateUseCase().collect { state ->
                val active =
                    state.transfers.filter {
                        it.status == TransferStatus.Transferring
                    }
                val message =
                    when {
                        active.isNotEmpty() -> "正在传输 ${active.size} 个文件 · ${active.sumOf {
                            it.transferredBytes
                        } / 1024} KB"
                        state.isRunning -> "服务端运行中 · 收到文件直接保存 · ${state.localIp}"
                        else -> "接收服务正在启动 · 收到文件后自动保存"
                    }
                val now = android.os.SystemClock.elapsedRealtime()
                if (message != lastText && (active.isEmpty() || now - lastPostedAt >= 1_000)) {
                    runCatching {
                        getSystemService(NotificationManager::class.java).notify(
                            ID,
                            createNotification(message = message),
                        )
                    }.mapError { error ->
                        RuntimeError(
                            message = "无法更新前台服务通知：${error.localizedMessage ?: "请重新开启服务"}",
                            cause = error,
                        )
                    }.onOk {
                        lastText = message
                        lastPostedAt = now
                    }.onErr { failure ->
                        isStopping = true
                        reportForegroundServiceFailureUseCase(failure = failure)
                        stopSelf()
                    }
                }
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == STOP) {
            isStopping = true
            starter?.cancel()
            starter =
                serviceScope.launch {
                    setForegroundServiceEnabledUseCase(isEnabled = false).onErr { settingError ->
                        reportForegroundServiceFailureUseCase(
                            failure = RuntimeError(
                                message = "无法停止前台服务：${settingError.message}",
                                cause = settingError.cause,
                            ),
                        )
                    }
                    stopSelf()
                }
            return START_NOT_STICKY
        }
        if (isStopping) return START_NOT_STICKY
        if (starter?.isActive != true) {
            starter =
                serviceScope.launch {
                    val settings = getSettingsUseCase()
                    if (!settings.isForegroundServiceEnabled || !hasNetworkPermissionUseCase()) {
                        stopSelf()
                    } else {
                        syncNetworkPermissionUseCase(isGranted = true)
                    }
                }
        }
        return START_STICKY
    }

    private fun createNotification(message: String): Notification {
        val launch =
            packageManager.getLaunchIntentForPackage(packageName)
                ?: Intent().setClassName(
                    packageName,
                    "$packageName.MainActivity",
                )
        val open =
            PendingIntent.getActivity(
                this,
                0,
                launch,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(
                    this,
                    TransferService::class.java,
                ).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        return NotificationCompat
            .Builder(
                this,
                CHANNEL,
            ).setSmallIcon(R.drawable.ic_service_notification)
            .setContentTitle("NativeSend · 前台接收服务")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(
                0,
                "停止服务",
                stop,
            ).build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        ServiceCompat.stopForeground(
            this,
            ServiceCompat.STOP_FOREGROUND_REMOVE,
        )
        syncForegroundServiceStateUseCase(isRunning = false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "local_transfer"
        private const val ID = 53317
        private const val STOP = "com.baidaidai.nativesend.STOP_SERVER"
    }
}
