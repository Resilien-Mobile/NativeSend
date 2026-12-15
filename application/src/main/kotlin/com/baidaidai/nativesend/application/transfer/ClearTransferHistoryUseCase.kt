package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.application.runtime.TransferRuntimeCoordinator
import javax.inject.Inject

class ClearTransferHistoryUseCase @Inject constructor(
    private val runtime: TransferRuntimeCoordinator,
) {
    suspend operator fun invoke() = runtime.clearHistory()
}
