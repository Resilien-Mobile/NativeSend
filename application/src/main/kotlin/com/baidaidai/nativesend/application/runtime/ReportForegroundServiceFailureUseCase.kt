package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

class ReportForegroundServiceFailureUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {
    operator fun invoke(error: Throwable) = transferRuntimeCoordinator.reportForegroundServiceFailure(error = error)
}
