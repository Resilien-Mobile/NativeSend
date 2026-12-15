package com.baidaidai.nativesend.data.transfer.module

import com.baidaidai.nativesend.data.transfer.gateway.TransferGatewayImpl
import com.baidaidai.nativesend.data.transfer.repository.TransferHistoryRepositoryImpl
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.repository.TransferHistoryRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideTransferModule {
    @Binds
    abstract fun provideTransferGateway(transferGatewayImpl: TransferGatewayImpl): TransferGateway

    @Binds
    abstract fun provideTransferHistoryRepository(
        transferHistoryRepositoryImpl: TransferHistoryRepositoryImpl,
    ): TransferHistoryRepository
}
