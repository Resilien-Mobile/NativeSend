package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

class AbortTransferUseCase @Inject constructor(
    private val gateway: TransferGateway,
) {
    operator fun invoke(id: String) = gateway.abortTransfer(transferId = id)
}
