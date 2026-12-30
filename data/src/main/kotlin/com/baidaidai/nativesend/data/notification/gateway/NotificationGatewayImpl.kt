package com.baidaidai.nativesend.data.notification.gateway

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.notification.gateway.RECEIVE_NOTIFICATION_CHANNEL_ID
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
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
 * 为接收审批与已提交文件提供通知领域接口，将审批通知的交互实现交给专属组件。
 *
 * @property context 应用级 Context，用于系统通知服务、权限检查和文件打开 PendingIntent；通知入口可在应用进程退出后使用。
 * @property incomingTransferNotifications 将真实前台服务通知切换为 CallStyle，系统拒绝与接听分别拒收和接收。
 * @property deviceNotificationIcons 复用审批图标规则，为已完成接收记录绘制原发送平台的图标。
 */
@Singleton
class NotificationGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val incomingTransferNotifications: IncomingTransferNotifications,
    private val deviceNotificationIcons: DeviceNotificationIcons,
) : NotificationGateway {

    // Android 系统通知服务
    private val notificationManager by lazy {

        requireNotNull(value = context.getSystemService(NotificationManager::class.java)) {

            "系统通知服务不可用"

        }

    }

    // 后台接收审批通知

    /**
     * 为尚未决定的来件发布系统 CallStyle，不受接收完成提醒开关影响。
     *
     * @param incomingRequest 当前待审批接收批次，用于展示来源并绑定操作身份。
     * @return 已关联服务并发布为 true，审批频道或通知禁用、服务未关联为 false；平台失败为通知领域错误。
     */
    override fun postIncomingTransferNotification(
        incomingRequest: IncomingRequest,
    ): Result<Boolean, NotificationError> = incomingTransferNotifications.postIncomingTransferNotification(
        incomingRequest = incomingRequest,
    )

    /**
     * 为仍匹配的审批恢复持续服务通知，已恢复或服务停止时保持幂等。
     *
     * @param requestId 已响应、取消或过期的待审批批次标识。
     * @return 该通知的清理结果；平台失败为通知领域错误，不影响其他通知。
     */
    override fun clearIncomingTransferNotification(
        requestId: String,
    ): Result<Unit, NotificationError> = incomingTransferNotifications.clearIncomingTransferNotification(
        requestId = requestId,
    )

    // 接收完成通知频道与系统能力检查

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
            canPostNotificationChannel(
                context = context,
                notificationManager = notificationManager,
                channelId = RECEIVE_NOTIFICATION_CHANNEL_ID,
            )

        }

    // 接收完成通知发布

    /**
     * 仅为已提交的接收文件发布通知；权限关闭时返回 false，发布失败则返回通知领域错误。
     *
     * @param record 已成功提交保存的接收记录；必须为 Receive、Completed 且 URI 非空，文件名、来源、类型及发送平台快照用于构造通知。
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

                    val openReceivedFilePendingIntent =
                        PendingIntent.getActivity(
                            context,
                            0,
                            createReceivedFileOpenIntent(receivedFileRecord = record),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    val notification =
                        NotificationCompat
                            .Builder(
                                context,
                                RECEIVE_NOTIFICATION_CHANNEL_ID,
                            )
                            .setSmallIcon(
                                deviceNotificationIcons.resolveDeviceIconResource(
                                    devicePlatform = record.peerDevicePlatform,
                                    deviceType = record.peerDeviceType,
                                ),
                            )
                            .setLargeIcon(
                                deviceNotificationIcons.createDeviceAvatar(
                                    devicePlatform = record.peerDevicePlatform,
                                    deviceType = record.peerDeviceType,
                                ),
                            )
                            .setContentTitle(getReceivedFileNotificationTitle(mimeType = record.mimeType))
                            .setContentText("${record.fileName} · 来自 ${record.peerName}")
                            .setContentIntent(openReceivedFilePendingIntent)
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

    // 已保存文件的系统打开入口

    /**
     * 为已保存文件构造系统打开方式选择器，按实际文件 URI 隔离不同通知的 PendingIntent。
     *
     * @param receivedFileRecord 已完成且文件 URI 非空的接收记录，提供实际文件地址、名称和内容类型。
     * @return 携带文件 URI、MIME 类型及临时只读授权的系统选择器；仅构造入口，由用户点击通知后启动。
     */
    private fun createReceivedFileOpenIntent(
        receivedFileRecord: TransferRecord,
    ): Intent {

        val receivedFileUri = Uri.parse(requireNotNull(value = receivedFileRecord.uri))
        val viewReceivedFileIntent = Intent(Intent.ACTION_VIEW)
            .apply {

                setDataAndType(receivedFileUri, receivedFileRecord.mimeType)
                clipData = ClipData.newRawUri(receivedFileRecord.fileName, receivedFileUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

            }
        return Intent
            .createChooser(
                viewReceivedFileIntent,
                "打开文件",
            )
            .apply {

                // 外层入口按实际文件区分，多个完成通知不会覆盖彼此的打开目标。
                data = receivedFileUri
                clipData = viewReceivedFileIntent.clipData
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

            }

    }

    // 接收完成通知文案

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
