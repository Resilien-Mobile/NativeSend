package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

/**
 * 将接收确认结果交给指定待审批会话，供接收方继续上传协商。
 *
 * @property transferGateway 持有待审批接收会话并恢复协商流程的传输适配接口。
 */
class RespondToTransferUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 向当前请求提交整批接收决定。仅首次有效响应生效，超时、撤销或已响应的请求不会影响后续申请。
     *
     * ```kotlin
     * respondToTransferUseCase(
     *     requestId = incomingRequest.id,
     *     isAccepted = false,
     * )
     * ```
     *
     * @param requestId 当前待审批接收请求的标识，来自面板或通知展示的同一份申请。
     * @param isAccepted 确认接收时传 true，拒绝整批内容时传 false。
     */
    operator fun invoke(
        requestId: String,
        isAccepted: Boolean,
    ) = transferGateway.respondToRequest(
        requestId = requestId,
        isAccepted = isAccepted,
    )

}
