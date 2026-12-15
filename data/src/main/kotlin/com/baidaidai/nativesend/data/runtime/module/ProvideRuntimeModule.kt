package com.baidaidai.nativesend.data.runtime.module

import com.baidaidai.nativesend.data.runtime.gateway.ForegroundServiceGatewayImpl
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideRuntimeModule {
    @Binds
    abstract fun provideForegroundServiceGateway(
        foregroundServiceGatewayImpl: ForegroundServiceGatewayImpl,
    ): ForegroundServiceGateway
}
