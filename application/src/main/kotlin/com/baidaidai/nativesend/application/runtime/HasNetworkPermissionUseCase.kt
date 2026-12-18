package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import javax.inject.Inject

class HasNetworkPermissionUseCase @Inject constructor(
    private val foregroundServiceGateway: ForegroundServiceGateway,
) {
    operator fun invoke() = foregroundServiceGateway.hasNetworkPermission()
}
