package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import javax.inject.Inject

class SendFilesUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {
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
