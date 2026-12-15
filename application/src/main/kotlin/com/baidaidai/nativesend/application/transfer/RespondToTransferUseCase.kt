package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

class RespondToTransferUseCase @Inject constructor(private val gateway: TransferGateway) {
    operator fun invoke(
        id: String,
        isAccepted: Boolean,
    ) = gateway.respondToRequest(
        requestId = id,
        isAccepted = isAccepted,
    )
}
