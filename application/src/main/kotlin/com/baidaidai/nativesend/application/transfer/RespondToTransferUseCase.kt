package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

class RespondToTransferUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {
    operator fun invoke(
        id: String,
        isAccepted: Boolean,
    ) = transferGateway.respondToRequest(
        requestId = id,
        isAccepted = isAccepted,
    )
}
