package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class ReportForegroundServiceFailureUseCase @Inject constructor(
    private val runtime: TransferRuntimeCoordinator,
) {
    operator fun invoke(error: Throwable) = runtime.reportForegroundServiceFailure(error = error)
}
