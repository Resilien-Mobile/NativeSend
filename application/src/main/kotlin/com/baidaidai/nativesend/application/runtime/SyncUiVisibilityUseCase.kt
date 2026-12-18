package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class SyncUiVisibilityUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {
    operator fun invoke(isVisible: Boolean) = transferRuntimeCoordinator.syncUiVisibility(isVisible = isVisible)
}
