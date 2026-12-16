package com.baidaidai.nativesend.data.transfer.module

import com.baidaidai.nativesend.data.transfer.gateway.TransferGatewayImpl
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideTransferModule {
    @Binds
    abstract fun provideTransferGateway(transferGatewayImpl: TransferGatewayImpl): TransferGateway
}
