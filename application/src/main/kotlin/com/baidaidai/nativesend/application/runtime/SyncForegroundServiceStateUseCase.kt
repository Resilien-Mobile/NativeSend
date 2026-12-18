package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class SyncForegroundServiceStateUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {
    operator fun invoke(isRunning: Boolean) =
        transferRuntimeCoordinator.syncForegroundServiceState(isRunning = isRunning)
}
