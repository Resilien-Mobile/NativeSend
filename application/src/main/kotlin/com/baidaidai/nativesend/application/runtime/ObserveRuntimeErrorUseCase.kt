package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class ObserveRuntimeErrorUseCase @Inject constructor(
    private val runtime: TransferRuntimeCoordinator,
) {
    operator fun invoke() = runtime.error
}
