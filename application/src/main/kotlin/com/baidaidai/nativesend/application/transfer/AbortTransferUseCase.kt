package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

/**
 * 按本机会话或传输记录标识取消整批上传或接收。
 *
 * @property transferGateway 定位活动会话并请求取消的传输适配接口。
 */
class AbortTransferUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 请求中止整批仍在进行的收发。已经完成的文件保留，过期操作忽略。
     *
     * ```kotlin
     * abortTransferUseCase(transferId = transferRecord.id)
     * ```
     *
     * @param transferId [SendFilesUseCase] 回调的本机会话标识，或活动列表中的单文件记录标识。
     */
    operator fun invoke(
        transferId: String
    ) = transferGateway.abortTransfer(transferId = transferId)

}
