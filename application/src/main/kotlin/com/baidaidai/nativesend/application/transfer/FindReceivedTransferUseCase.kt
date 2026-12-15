package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.domain.transfer.repository.TransferHistoryRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

class FindReceivedTransferUseCase @Inject constructor(
    private val gateway: TransferGateway,
    private val historyRepository: TransferHistoryRepository,
) {
    suspend operator fun invoke(id: String) =
        (
            gateway
                .observeTransferState()
                .value.transfers
                .firstOrNull { it.id == id }
                ?: historyRepository.observeTransfers().first().firstOrNull { it.id == id }
            )?.takeIf {
            it.direction == Direction.Receive && it.status == TransferStatus.Completed &&
                !it.uri.isNullOrBlank()
        }
}
