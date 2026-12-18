package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class ObserveForegroundServiceStateUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {
    operator fun invoke() = transferRuntimeCoordinator.foregroundServiceState
}
