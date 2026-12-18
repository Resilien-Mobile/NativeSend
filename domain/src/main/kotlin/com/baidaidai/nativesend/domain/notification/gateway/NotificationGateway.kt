package com.baidaidai.nativesend.domain.notification.gateway

import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.github.michaelbull.result.Result

/** 封装接收审批与接收完成通知，两个用途使用独立频道和发布策略。 */
interface NotificationGateway {

    // 来件审批通知

    /**
     * 为待确认接收请求发布 CallStyle；系统拒绝按钮拒收，接听按钮接收，不依赖完成提醒开关。
     *
     * @param incomingRequest 尚未得到用户决定的接收请求，提供审批身份、来源及文件清单。
     * @return 已关联前台服务并发布时为 true；权限或频道禁用、服务未就绪时为 false，平台失败返回通知领域错误。
     */
    fun postIncomingTransferNotification(
        incomingRequest: IncomingRequest,
    ): Result<Boolean, NotificationError>

    /**
     * 将指定请求的审批样式恢复为持续服务状态，不移除必须保留的前台通知或已完成文件通知。
     *
     * @param requestId 已响应、撤销或超时的接收请求标识；已恢复、服务已停止或不是当前请求时按成功处理。
     * @return 通知撤销结果；平台清理失败时返回保留原始原因的通知领域错误。
     */
    fun clearIncomingTransferNotification(
        requestId: String,
    ): Result<Unit, NotificationError>

    // 接收完成通知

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
