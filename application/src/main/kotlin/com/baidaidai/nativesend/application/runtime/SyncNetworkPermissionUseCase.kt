package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class SyncNetworkPermissionUseCase @Inject constructor(
    private val runtime: TransferRuntimeCoordinator,
) {
    operator fun invoke(isGranted: Boolean) = runtime.syncNetworkPermission(isGranted = isGranted)
}
