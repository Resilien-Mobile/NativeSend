package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

class RegisterPeerUseCase @Inject constructor(
    private val gateway: TransferGateway,
) {
    suspend operator fun invoke(address: String) = gateway.registerPeer(address = address.trim())
}
