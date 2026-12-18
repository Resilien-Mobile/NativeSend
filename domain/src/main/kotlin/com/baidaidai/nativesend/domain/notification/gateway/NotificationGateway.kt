package com.baidaidai.nativesend.domain.notification.gateway

import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.github.michaelbull.result.Result

/** 封装接收完成通知能力检查与通知发布的领域契约。 */
interface NotificationGateway {

    /**
     * 检查前确保接收通知频道已注册，再确认系统权限、应用和频道是否允许展示通知。
     *
     * @return 通知是否可展示；系统或频道正常禁用返回 false，检查异常返回通知领域错误。
     */
    fun canPostReceiveNotifications(): Result<Boolean, NotificationError>

    /**
     * 为已保存的接收文件发布系统通知；正常禁用返回 false，平台失败返回领域错误。
     *
     * @param record 已成功提交保存的接收文件记录；名称、内容类型和保存 URI 用于通知及打开文件入口。
     * @return 通知成功发布时为 true，系统权限或频道禁用、记录尚未完成接收或缺少 URI 时为 false；平台发布失败时返回通知领域错误。
     */
    fun postReceivedFileNotification(
        record: TransferRecord
    ): Result<Boolean, NotificationError>

}

/** 文件保存完成后使用的系统通知频道标识，与系统设置入口共享。 */
const val RECEIVE_NOTIFICATION_CHANNEL_ID = "received_files"
