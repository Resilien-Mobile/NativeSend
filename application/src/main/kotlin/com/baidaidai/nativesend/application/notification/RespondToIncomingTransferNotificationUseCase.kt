package com.baidaidai.nativesend.application.notification

import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.application.transfer.RespondToTransferUseCase
import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 根据后台审批通知绑定的请求标识提交决定，然后恢复原有服务通知。
 *
 * @property observeTransferStateUseCase 读取仍在等待用户确认的批次。
 * @property respondToTransferUseCase 向接收会话提交决定，首次有效决定后不可覆盖。
 * @property notificationGateway 清理原通知，保留其他请求和接收完成提醒。
 */
class RespondToIncomingTransferNotificationUseCase @Inject constructor(
    private val observeTransferStateUseCase: ObserveTransferStateUseCase,
    private val respondToTransferUseCase: RespondToTransferUseCase,
    private val notificationGateway: NotificationGateway,
) {

    /**
     * 过期或重复操作只清理原通知，不创建新会话。由调用方管理广播和协程生命周期。
     *
     * ```
     * respondToIncomingTransferNotificationUseCase(requestId = requestId, isAccepted = true)
     *     .onErr(transferRuntimeCoordinator::reportRuntimeError)
     * ```
     *
     * @param requestId 用户点击的通知所绑定的待审批会话标识。
     * @param isAccepted 接收按钮为 true，拒绝按钮为 false。
     * @return 清理通知的结果。恢复通知失败不会撤销已提交的接收决定。
     */
    operator fun invoke(
        requestId: String,
        isAccepted: Boolean,
    ): Result<Unit, NotificationError> {

        val pendingRequest = observeTransferStateUseCase()
            .value
            .incoming
        if (pendingRequest?.id == requestId) {

            respondToTransferUseCase(
                requestId = requestId,
                isAccepted = isAccepted,
            )

        }
        return notificationGateway.clearIncomingTransferNotification(requestId = requestId)

    }

}
