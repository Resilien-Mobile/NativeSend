package com.baidaidai.nativesend.data.file.module

import com.baidaidai.nativesend.data.file.gateway.FileGatewayImpl
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideFileModule {
    @Binds
    abstract fun provideFileGateway(fileGatewayImpl: FileGatewayImpl): FileGateway
}
