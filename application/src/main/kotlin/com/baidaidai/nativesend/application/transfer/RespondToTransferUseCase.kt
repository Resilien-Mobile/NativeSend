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
     * 将接收确认结果交给指定待审批会话，供接收方继续上传协商。
     *
     * @param requestId 当前待审批接收会话标识，用于防止确认结果应用到其他请求。
     * @param isAccepted 用户允许本次接收时为 true；false 会结束该请求的接收协商。
     */
    operator fun invoke(
        requestId: String,
        isAccepted: Boolean,
    ) = transferGateway.respondToRequest(
        requestId = requestId,
        isAccepted = isAccepted,
    )

}
