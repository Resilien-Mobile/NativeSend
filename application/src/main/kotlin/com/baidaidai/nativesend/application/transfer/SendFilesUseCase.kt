package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import javax.inject.Inject

class SendFilesUseCase @Inject constructor(
    private val gateway: TransferGateway,
) {
    suspend operator fun invoke(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
    ) {
        require(files.isNotEmpty()) { "请先选择文件、照片或文本" }
        gateway.send(
            peer = peer,
            files = files,
            pin = pin,
        )
    }
}
