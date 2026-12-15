package com.baidaidai.nativesend.data.notification.gateway

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway.Companion.RECEIVED_TRANSFER_ID
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway.Companion.RECEIVE_CHANNEL_ID
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** One audible notification for each committed incoming file, separate from the quiet service. */
@Singleton
class NotificationGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationGateway {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannel(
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
    override fun canPostReceiveNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(RECEIVE_CHANNEL_ID) ?: return false
        if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
        val groupId = channel.group
        if (groupId != null && manager.getNotificationChannelGroup(groupId)?.isBlocked == true) return false
        return true
    }

    override fun postReceivedFileNotification(record: TransferRecord): Boolean {
        if (record.direction != Direction.Receive || record.status != TransferStatus.Completed ||
            record.uri.isNullOrBlank() ||
            !canPostReceiveNotifications()
        ) {
            return false
        }
        return try {
            val open =
                PendingIntent.getActivity(
                    context,
                    0,
                    openIntent(record = record),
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
            manager.notify(
                record.id,
                NOTIFICATION_ID,
                notification,
            )
            true
        } catch (_: SecurityException) {
            // Permission can change between checking it and posting the notification.
            false
        } catch (_: RuntimeException) {
            // A notification subsystem failure must never fail a completed file transfer.
            false
        }
    }

    /** Carries only an identifier; MainActivity resolves it against this app's own transfer ledger. */
    internal fun openIntent(record: TransferRecord): Intent =
        (
            context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent().setClassName(
                    context.packageName,
                    "com.baidaidai.nativesend.MainActivity",
                )
            ).apply {
            action = "${context.packageName}.OPEN_RECEIVED_FILE"
            data =
                Uri
                    .Builder()
                    .scheme("nativesend")
                    .authority("received")
                    .appendPath(record.id)
                    .build()
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(
                RECEIVED_TRANSFER_ID,
                record.id,
            )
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
