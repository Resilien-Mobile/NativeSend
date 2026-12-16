package com.baidaidai.nativesend.domain.runtime.gateway

import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.github.michaelbull.result.Result

interface ForegroundServiceGateway {
    fun hasNetworkPermission(): Boolean

    fun startForegroundService(): Result<Unit, RuntimeError>

    fun stopForegroundService(): Result<Unit, RuntimeError>
}
