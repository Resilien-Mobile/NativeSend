package com.baidaidai.nativesend.data.notification.gateway

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import com.baidaidai.nativesend.core.notification.TransferServiceNotificationHost
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.ACCEPT_INCOMING_TRANSFER_ACTION
import com.baidaidai.nativesend.domain.notification.gateway.INCOMING_TRANSFER_NOTIFICATION_CHANNEL_ID
import com.baidaidai.nativesend.domain.notification.gateway.INCOMING_TRANSFER_REQUEST_ID_EXTRA
import com.baidaidai.nativesend.domain.notification.gateway.REJECT_INCOMING_TRANSFER_ACTION
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.github.michaelbull.result.Result
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val INCOMING_TRANSFER_NOTIFICATION_RECEIVER_CLASS_NAME =
    "com.baidaidai.nativesend.service.receiver.IncomingTransferActionReceiver"

/**
 * 使用 CallStyle 临时替换真实接收服务的前台通知，系统拒绝与接听按钮分别拒收和接收。
 *
 * @property context 应用级 Context，用于创建通知频道、显式审批广播和返回应用的入口。
 * @property transferServiceNotificationHost 在真实服务实例上串行切换审批与持续通知，服务销毁后不再发布。
 * @property deviceNotificationIcons 根据发送端平台选择本地品牌图标并绘制 CallStyle 设备头像。
 */
@Singleton
class IncomingTransferNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val transferServiceNotificationHost: TransferServiceNotificationHost,
    private val deviceNotificationIcons: DeviceNotificationIcons,
) {

    // Android 通知服务
    private val notificationManager by lazy {

        requireNotNull(value = context.getSystemService(NotificationManager::class.java)) {

            "系统通知服务不可用"

        }

    }

    // 待接收请求发布与清理

    /**
     * 通过接收服务发布系统来电样式；拒绝按钮拒收，接听按钮接收，正文入口只返回应用。
     *
     * @param incomingRequest 当前等待审批的接收批次，包含来源名称及待接收清单。
     * @return 发布成功为 true；系统授权、频道关闭或服务未关联时为 false，平台异常返回通知领域错误。
     */
    fun postIncomingTransferNotification(
        incomingRequest: IncomingRequest,
    ): Result<Boolean, NotificationError> = catchingResult(
        mapError = { error ->

            NotificationError(
                message = "无法显示接收确认通知：${error.localizedMessage ?: "未知错误"}",
                cause = error,
            )

        },
    ) {

        ensureIncomingTransferNotificationChannel()
        if (!canPostNotificationChannel(
                context = context,
                notificationManager = notificationManager,
                channelId = INCOMING_TRANSFER_NOTIFICATION_CHANNEL_ID,
            )
        ) {

            return@catchingResult false

        }
        val requestDescription = createIncomingTransferDescription(incomingRequest = incomingRequest)
        val sendingDevice = Person
            .Builder()
            .setName(
                incomingRequest.peer.alias.ifBlank {

                    incomingRequest.peer.ip.ifBlank {

                        "附近设备"

                    }

                },
            )
            .setKey(incomingRequest.peer.id)
            .setIcon(
                IconCompat.createWithBitmap(
                    deviceNotificationIcons.createDeviceAvatar(
                        devicePlatform = incomingRequest.peer.devicePlatform,
                        deviceType = incomingRequest.peer.deviceType,
                    ),
                ),
            )
            .setImportant(true)
            .build()
        val notification = NotificationCompat
            .Builder(
                context,
                INCOMING_TRANSFER_NOTIFICATION_CHANNEL_ID,
            )
            .setSmallIcon(
                deviceNotificationIcons.resolveDeviceIconResource(
                    devicePlatform = incomingRequest.peer.devicePlatform,
                    deviceType = incomingRequest.peer.deviceType,
                ),
            )
            .setContentTitle("${incomingRequest.peer.alias} 请求发送内容")
            .setContentText(requestDescription)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    sendingDevice,
                    createApprovalActionIntent(
                        requestId = incomingRequest.id,
                        action = REJECT_INCOMING_TRANSFER_ACTION,
                    ),
                    createApprovalActionIntent(
                        requestId = incomingRequest.id,
                        action = ACCEPT_INCOMING_TRANSFER_ACTION,
                    ),
                ),
            )
            .addPerson(sendingDevice)
            .setContentIntent(createOpenApplicationIntent(requestId = incomingRequest.id))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(false)
            .setOngoing(true)
            .build()
        transferServiceNotificationHost.publishIncomingTransferNotification(
            requestId = incomingRequest.id,
            incomingNotification = notification,
        )

    }

    /**
     * 仅恢复仍与指定批次匹配的持续服务通知，不移除前台服务记录或文件接收完成通知。
     *
     * @param requestId 已审批、超时或取消的原始接收批次标识。
     * @return 恢复或已无需恢复时为 Ok；前台通知恢复异常时返回通知领域错误。
     */
    fun clearIncomingTransferNotification(
        requestId: String,
    ): Result<Unit, NotificationError> = catchingResult(
        mapError = { error ->

            NotificationError(
                message = "无法撤销接收确认通知：${error.localizedMessage ?: "未知错误"}",
                cause = error,
            )

        },
    ) {

        transferServiceNotificationHost.restoreServiceNotificationAfterApproval(
            requestId = requestId,
        )

    }

    // 频道与请求展示

    /** 创建独立高重要性审批频道；不复用用户可关闭的接收完成提醒频道。 */
    private fun ensureIncomingTransferNotificationChannel() {

        notificationManager.createNotificationChannel(
            NotificationChannel(
                INCOMING_TRANSFER_NOTIFICATION_CHANNEL_ID,
                "接收确认",
                NotificationManager.IMPORTANCE_HIGH,
            )
                .apply {

                    description = "后台收到文件、图片或文字时，由你选择接收或拒绝"
                    enableVibration(true)

                },
        )

    }

    /**
     * 生成来件清单预览，不在系统通知中暴露文本正文。
     *
     * @param incomingRequest 待接收请求，文件名称最多显示前三项，剩余数量单独说明。
     * @return 包含总项数、文件名和等待确认提示的通知正文。
     */
    private fun createIncomingTransferDescription(
        incomingRequest: IncomingRequest,
    ): String {

        val fileNames = incomingRequest.files
            .take(n = 3)
            .joinToString(separator = "、") { sharedFile ->

                sharedFile.name

            }
        val remainingFilesDescription = if (incomingRequest.files.size > 3) "等" else ""
        return "${incomingRequest.files.size} 个项目：$fileNames$remainingFilesDescription\n接听即接收，拒绝即拒收"

    }

    // 显式操作入口与独立 PendingIntent 标识

    /**
     * 创建绑定单次审批请求的应用内广播，不授予其他应用发送任意审批操作的能力。
     *
     * @param requestId 原始待审批会话标识，同时用于广播数据和业务参数。
     * @param action 接收或拒绝的内部操作名称；两个操作拥有不同 PendingIntent 身份。
     * @return 不可变且指向未导出 Receiver 的独立广播 PendingIntent。
     */
    private fun createApprovalActionIntent(
        requestId: String,
        action: String,
    ): PendingIntent {

        val approvalIntent = Intent(action)
            .setClassName(
                context,
                INCOMING_TRANSFER_NOTIFICATION_RECEIVER_CLASS_NAME,
            )
            .setData(createRequestActionUri(requestId = requestId, action = action))
            .putExtra(INCOMING_TRANSFER_REQUEST_ID_EXTRA, requestId)
        return PendingIntent.getBroadcast(
            context,
            0,
            approvalIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    }

    /**
     * 构造返回当前应用的入口；只展示接收弹窗，不替用户作出审批决定。
     *
     * @param requestId 使本次待确认通知入口与其他批次的 PendingIntent 保持独立的请求标识。
     * @return 指向应用启动 Activity 的不可变入口，已经打开时复用原有界面实例。
     */
    private fun createOpenApplicationIntent(
        requestId: String,
    ): PendingIntent {

        val applicationIntent = requireNotNull(value = context.packageManager.getLaunchIntentForPackage(context.packageName)) {

            "无法找到应用入口"

        }
            .setData(createRequestActionUri(requestId = requestId, action = "open"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            applicationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    }

    /**
     * 为同批次的正文入口、接收与拒绝动作分别生成稳定身份，避免参数被新通知覆盖。
     *
     * @param requestId 接收批次标识，作为 URI 路径的一段自动转义。
     * @param action 本次通知动作的标识，同批次不同动作也必须拥有独立 URI。
     * @return 仅用于 PendingIntent 身份区分的应用内部 URI，不解析或打开远端地址。
     */
    private fun createRequestActionUri(
        requestId: String,
        action: String,
    ): Uri = Uri
        .Builder()
        .scheme("nativesend")
        .authority("incoming-transfer")
        .appendPath(requestId)
        .appendPath(action)
        .build()

}
