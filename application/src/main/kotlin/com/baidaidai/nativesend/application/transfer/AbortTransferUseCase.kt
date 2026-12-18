package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

class AbortTransferUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {
    operator fun invoke(id: String) = transferGateway.abortTransfer(transferId = id)
}
