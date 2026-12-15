package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

class ObserveReceivedFilesUseCase @Inject constructor(
    private val gateway: TransferGateway,
) {
    operator fun invoke() = gateway.observeReceivedFiles()
}
