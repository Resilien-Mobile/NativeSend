package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 校验待发送内容后启动目标设备的一次文件发送批次，失败返回传输领域错误。
 *
 * @property transferGateway 执行目标设备身份确认、接收协商与逐文件上传的传输适配接口。
 */
class SendFilesUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 校验待发送内容后启动目标设备的一次文件发送批次，失败返回传输领域错误。
     *
     * @param peer 本批文件的目标设备，提供连接地址、端口、协议和预期证书指纹。
     * @param files 已解析且可读取的共享项；必须至少包含一项，按该批次发起接收协商。
     * @param pin 接收端要求的可选 PIN；未启用校验或尚未输入时可为空。
     * @return 本批次发送结果；空文件列表、协商拒绝或上传失败时返回传输领域错误。
     */
    suspend operator fun invoke(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
    ): Result<Unit, TransferError> {

        if (files.isEmpty()) {

            return Err(error = TransferError(message = "请先选择文件、照片或文本"))

        }
        return transferGateway.send(
            peer = peer,
            files = files,
            pin = pin,
        )

    }

}
