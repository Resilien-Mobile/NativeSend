package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class ObserveForegroundServiceStateUseCase @Inject constructor(
    private val runtime: TransferRuntimeCoordinator,
) {
    operator fun invoke() = runtime.foregroundServiceState
}
