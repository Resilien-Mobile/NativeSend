package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

/**
 * 按传输记录标识取消对应会话，并关闭仍在运行的上传或接收。
 *
 * @property transferGateway 根据单文件记录查找所属会话并请求取消的传输适配接口。
 */
class AbortTransferUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 按传输记录标识取消对应会话，并关闭仍在运行的上传或接收。
     *
     * @param transferId 要取消的本机单文件记录标识；取消会作用于该记录所属的整个收发会话。
     */
    operator fun invoke(
        transferId: String
    ) = transferGateway.abortTransfer(transferId = transferId)

}
