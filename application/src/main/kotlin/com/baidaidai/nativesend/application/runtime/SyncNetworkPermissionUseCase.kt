package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class SyncNetworkPermissionUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {
    operator fun invoke(isGranted: Boolean) = transferRuntimeCoordinator.syncNetworkPermission(isGranted = isGranted)
}
