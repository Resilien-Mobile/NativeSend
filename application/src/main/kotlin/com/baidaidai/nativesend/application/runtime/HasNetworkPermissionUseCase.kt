package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import javax.inject.Inject

class HasNetworkPermissionUseCase @Inject constructor(
    private val gateway: ForegroundServiceGateway,
) {
    operator fun invoke() = gateway.hasNetworkPermission()
}
