package com.baidaidai.nativesend.data.notification.gateway

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.baidaidai.nativesend.core.R
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway.Companion.RECEIVE_CHANNEL_ID
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** One audible notification for each committed incoming file, separate from the quiet service. */
@Singleton
class NotificationGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationGateway {
    private val notificationManager by lazy {
        requireNotNull(value = context.getSystemService(NotificationManager::class.java)) { "系统通知服务不可用" }
    }

    private fun ensureReceiveNotificationChannel() {
        notificationManager.createNotificationChannel(
            NotificationChannel(
                RECEIVE_CHANNEL_ID,
                "收到文件",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "文件、图片和文本接收保存完成后的提醒"
                enableVibration(true)
                setSound(
                    Settings.System.DEFAULT_NOTIFICATION_URI,
                    AudioAttributes
                        .Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            },
        )
    }

    /** Consults both the runtime permission and the user's app/channel notification controls. */
    override fun canPostReceiveNotifications(): Result<Boolean, NotificationError> =
        catchingResult(
            mapError = { error ->
                NotificationError(
                    message = "无法检查接收通知状态：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )
            },
        ) {
            ensureReceiveNotificationChannel()
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return@catchingResult false
            }
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return@catchingResult false
            val channel = requireNotNull(value = notificationManager.getNotificationChannel(RECEIVE_CHANNEL_ID)) {
                "无法创建接收通知渠道"
            }
            if (channel.importance == NotificationManager.IMPORTANCE_NONE) return@catchingResult false
            val groupId = channel.group
            if (groupId != null && notificationManager.getNotificationChannelGroup(groupId)?.isBlocked == true) {
                return@catchingResult false
            }
            true
        }

    override fun postReceivedFileNotification(record: TransferRecord): Result<Boolean, NotificationError> {
        if (record.direction != Direction.Receive || record.status != TransferStatus.Completed ||
            record.uri.isNullOrBlank()
        ) {
            return Ok(value = false)
        }
        return canPostReceiveNotifications().andThen { canPostReceiveNotifications ->
            if (!canPostReceiveNotifications) return@andThen Ok(value = false)
            catchingResult(
                mapError = { error ->
                    NotificationError(
                        message = "无法发送文件接收通知：${error.localizedMessage ?: "未知错误"}",
                        cause = error,
                    )
                },
            ) {
                val open =
                    PendingIntent.getActivity(
                        context,
                        0,
                        createOpenFileIntent(record = record),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                val notification =
                    NotificationCompat
                        .Builder(
                            context,
                            RECEIVE_CHANNEL_ID,
                        ).setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle(titleForMime(mimeType = record.mimeType))
                        .setContentText("${record.fileName} · 来自 ${record.peerName}")
                        .setContentIntent(open)
                        .setCategory(NotificationCompat.CATEGORY_STATUS)
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                        .setAutoCancel(true)
                        .build()
                notificationManager.notify(
                    record.id,
                    NOTIFICATION_ID,
                    notification,
                )
                true
            }
        }
    }

    /** 创建用于打开已保存文件的 Intent，应用进程退出后仍可使用。 */
    internal fun createOpenFileIntent(record: TransferRecord): Intent {
        val uri = Uri.parse(requireNotNull(value = record.uri))
        val viewIntent =
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(
                    uri,
                    record.mimeType,
                )
                clipData =
                    ClipData.newRawUri(
                        record.fileName,
                        uri,
                    )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        return Intent.createChooser(
            viewIntent,
            "打开文件",
        ).apply {
            // Chooser extras do not distinguish PendingIntents; each file URI does.
            data = uri
            clipData = viewIntent.clipData
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    internal fun titleForMime(mimeType: String): String {
        val mime = mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
        return when {
            mime.startsWith("image/") -> "收到图片"
            mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" ||
                mime.endsWith("+json") ||
                mime.endsWith("+xml") -> "收到文本"
            else -> "收到文件"
        }
    }

    companion object {
        private const val NOTIFICATION_ID = 1001
    }
}
