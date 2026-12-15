package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class SyncUiVisibilityUseCase @Inject constructor(
    private val runtime: TransferRuntimeCoordinator,
) {
    operator fun invoke(isVisible: Boolean) = runtime.syncUiVisibility(isVisible = isVisible)
}
