package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import javax.inject.Inject

class ReportForegroundServiceFailureUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {
    operator fun invoke(failure: RuntimeError) = transferRuntimeCoordinator.reportForegroundServiceFailure(failure = failure)
}
