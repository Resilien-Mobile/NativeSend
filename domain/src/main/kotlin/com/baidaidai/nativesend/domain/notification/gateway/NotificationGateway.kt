package com.baidaidai.nativesend.domain.notification.gateway

import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.github.michaelbull.result.Result

/** 封装接收审批与接收完成通知，两个用途使用独立频道和发布策略。 */
interface NotificationGateway {

    // 来件审批通知

    /**
     * 在前台服务的持续通知上显示审批操作。用户选择“拒绝”或“接听”时才提交对应决定。
     * 此操作使用独立的审批频道，不受接收完成提醒开关影响。
     *
     * ```kotlin
     * val approvalResult = notificationGateway.postIncomingTransferNotification(
     *     incomingRequest = incomingRequest,
     * )
     * ```
     *
     * @param incomingRequest 等待审批的请求，提供来源设备、文件清单和用于校验按钮操作的请求标识。
     * @return 提交成功为 true，权限或频道禁用、服务未就绪时为 false，平台调用失败返回 [NotificationError]。
     */
    fun postIncomingTransferNotification(
        incomingRequest: IncomingRequest,
    ): Result<Boolean, NotificationError>

    /**
     * 审批结束或界面恢复可见时，将匹配的审批通知还原为最新服务状态。不会停止服务或撤销文件完成通知。
     *
     * ```kotlin
     * val restoreResult = notificationGateway.clearIncomingTransferNotification(
     *     requestId = incomingRequest.id,
     * )
     * ```
     *
     * @param requestId 要撤下审批操作的请求标识。旧请求不能清除新请求的审批入口。
     * @return 已还原、请求不匹配或服务已停止时均成功。系统更新失败返回 [NotificationError]。
     */
    fun clearIncomingTransferNotification(
        requestId: String,
    ): Result<Unit, NotificationError>

    // 接收完成通知

    /**
     * 确保接收完成频道已注册，再查询系统权限、应用和频道开关。检查过程中不会请求权限或修改应用内偏好。
     *
     * ```kotlin
     * val availability = notificationGateway.canPostReceiveNotifications()
     * ```
     *
     * @return 允许发布时为 true，权限缺失或任一相关开关关闭时为 false，注册或查询失败返回 [NotificationError]。
     */
    fun canPostReceiveNotifications(): Result<Boolean, NotificationError>

    /**
     * 为一个已保存文件发布接收完成通知。调用方先检查用户偏好，点击通知时再由系统选择应用打开原文件。
     *
     * ```kotlin
     * val notificationResult = notificationGateway.postReceivedFileNotification(record = receivedFile)
     * ```
     *
     * @param record 已成功提交保存的接收记录，提供名称、来源、内容类型和可读取的本机 URI。
     * @return 成功提交为 true。非已完成的接收记录、缺少 URI 或通知禁用时为 false，平台失败返回 [NotificationError]。
     */
    fun postReceivedFileNotification(
        record: TransferRecord
    ): Result<Boolean, NotificationError>

}
