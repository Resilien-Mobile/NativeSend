package com.baidaidai.nativesend.domain.runtime.gateway

interface ForegroundServiceGateway {
    fun hasNetworkPermission(): Boolean

    fun startForegroundService()

    fun stopForegroundService()
}
