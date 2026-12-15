package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class SyncForegroundServiceStateUseCase @Inject constructor(
    private val runtime: TransferRuntimeCoordinator,
) {
    operator fun invoke(isRunning: Boolean) = runtime.syncForegroundServiceState(isRunning = isRunning)
}
