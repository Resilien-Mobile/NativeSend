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
import com.baidaidai.nativesend.domain.notification.gateway.RECEIVE_NOTIFICATION_CHANNEL_ID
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

private const val RECEIVED_FILE_NOTIFICATION_ID = 1001

/**
 * 为已提交的接收文件发布独立通知，通知渠道和权限检查均在领域结果边界内执行。
 *
 * @property context 应用级 Context，用于系统通知服务、权限检查和文件打开 PendingIntent；通知入口可在应用进程退出后使用。
 */
@Singleton
class NotificationGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : NotificationGateway {

    // Android 系统通知服务
    private val notificationManager by lazy {

        requireNotNull(value = context.getSystemService(NotificationManager::class.java)) {

            "系统通知服务不可用"

        }

    }

    // 接收通知频道与系统能力检查

    /** 创建或更新接收完成通知渠道，保留 Android 对用户已修改渠道设置的控制。 */
    private fun ensureReceivedFileNotificationChannel() {

        notificationManager.createNotificationChannel(
            NotificationChannel(
                RECEIVE_NOTIFICATION_CHANNEL_ID,
                "收到文件",
                NotificationManager.IMPORTANCE_DEFAULT,
            )
                .apply {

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

    /**
     * 先注册或更新接收通知频道，再检查系统权限、应用通知、频道与分组开关；不发起权限申请。
     *
     * @return 频道注册完成且所有系统开关允许时为 true；权限、应用、频道或分组禁用时为 false，注册或查询异常时返回通知领域错误。
     */
    override fun canPostReceiveNotifications(): Result<Boolean, NotificationError> =
        catchingResult(
            mapError = { error ->

                NotificationError(
                    message = "无法检查接收通知状态：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )

            },
        ) {

            ensureReceivedFileNotificationChannel()
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {

                return@catchingResult false

            }
            if (!NotificationManagerCompat
                    .from(context)
                    .areNotificationsEnabled()) return@catchingResult false
            val channel = requireNotNull(value = notificationManager.getNotificationChannel(RECEIVE_NOTIFICATION_CHANNEL_ID)) {

                "无法创建接收通知渠道"

            }
            if (channel.importance == NotificationManager.IMPORTANCE_NONE) return@catchingResult false
            val groupId = channel.group
            if (groupId != null && notificationManager
                    .getNotificationChannelGroup(groupId)
                    ?.isBlocked == true) {

                return@catchingResult false

            }
            true

        }

    // 接收完成通知发布

    /**
     * 仅为已提交的接收文件发布通知；权限关闭时返回 false，发布失败则返回通知领域错误。
     *
     * @param record 已成功提交保存的接收记录；必须为 Receive、Completed 且 URI 非空，文件名、来源和类型用于构造通知。
     * @return 成功发布时为 true；记录不满足完成条件、缺少 URI 或通知禁用时为 false，频道检查或平台发布失败时返回通知领域错误。
     */
    override fun postReceivedFileNotification(
        record: TransferRecord
    ): Result<Boolean, NotificationError> {

        if (record.direction != Direction.Receive || record.status != TransferStatus.Completed ||
            record.uri.isNullOrBlank()
        ) {

            return Ok(value = false)

        }
        return canPostReceiveNotifications()
            .andThen { canPostReceiveNotifications ->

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
                            createReceivedFileOpenIntent(record = record),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    val notification =
                        NotificationCompat
                            .Builder(
                                context,
                                RECEIVE_NOTIFICATION_CHANNEL_ID,
                            )
                            .setSmallIcon(R.drawable.ic_notification)
                            .setContentTitle(getReceivedFileNotificationTitle(mimeType = record.mimeType))
                            .setContentText("${record.fileName} · 来自 ${record.peerName}")
                            .setContentIntent(open)
                            .setCategory(NotificationCompat.CATEGORY_STATUS)
                            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                            .setAutoCancel(true)
                            .build()
                    notificationManager.notify(
                        record.id,
                        RECEIVED_FILE_NOTIFICATION_ID,
                        notification,
                    )
                    true

                }

            }

    }

    // 文件打开入口与通知文案

    /**
     * 创建用于打开已保存文件的 Intent，应用进程退出后仍可使用。
     *
     * @param record URI 非空的已保存文件记录，提供打开目标、MIME 类型和授权 ClipData 的文件名称。
     * @return 带独立文件 URI 标识及临时读取授权的系统打开方式选择 Intent；此处仅构造，不启动 Activity。
     */
    private fun createReceivedFileOpenIntent(
        record: TransferRecord
    ): Intent {

        val uri = Uri.parse(requireNotNull(value = record.uri))
        val viewIntent =
            Intent(Intent.ACTION_VIEW)
                .apply {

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
        return Intent
            .createChooser(
                viewIntent,
                "打开文件",
            )
            .apply {

                // 每个文件 URI 单独标识 PendingIntent，避免选择器附加数据被其他文件覆盖。
                data = uri
                clipData = viewIntent.clipData
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

            }

    }

    /**
     * 按规范化 MIME 类型选择收到图片、文本或文件的通知标题。
     *
     * @param mimeType 文件声明的内容类型；先去除附加参数、首尾空白并转为小写，再将图片和文本及 JSON/XML 类内容分类。
     * @return “收到图片”“收到文本”或未知类型使用的“收到文件”，用于接收完成通知标题。
     */
    private fun getReceivedFileNotificationTitle(
        mimeType: String
    ): String {

        val mime = mimeType
            .substringBefore(';')
            .trim()
            .lowercase(Locale.ROOT)
        return when {

            mime.startsWith("image/") -> "收到图片"
            mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" ||
                mime.endsWith("+json") ||
                mime.endsWith("+xml") -> "收到文本"
            else -> "收到文件"

        }

    }

}
