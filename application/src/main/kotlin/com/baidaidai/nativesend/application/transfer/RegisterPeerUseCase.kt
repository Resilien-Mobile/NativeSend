package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import javax.inject.Inject

class RegisterPeerUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {
    suspend operator fun invoke(address: String): Result<Unit, TransferError> {
        if (address.isBlank()) {
            return Err(error = TransferError(message = "请输入设备地址"))
        }
        return transferGateway.registerPeer(address = address.trim())
    }
}
