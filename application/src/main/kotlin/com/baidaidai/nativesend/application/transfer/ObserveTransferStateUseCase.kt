package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

class ObserveTransferStateUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {
    operator fun invoke() = transferGateway.observeTransferState()
}
