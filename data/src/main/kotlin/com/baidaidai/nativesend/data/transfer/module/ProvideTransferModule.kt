package com.baidaidai.nativesend.data.transfer.module

import com.baidaidai.nativesend.data.transfer.gateway.TransferGatewayImpl
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 声明传输接口与网络引擎数据实现之间的 Hilt 绑定。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideTransferModule {

    /**
     * 将传输接口绑定到本机 LocalSend 网络实现，保持应用层与网络细节隔离。
     *
     * @param transferGatewayImpl 将传输契约委托给网络引擎、统一管理状态与领域结果的数据实现。
     * @return 供应用层执行设备发现、文件发送和接收控制的传输领域接口。
     */
    @Binds
    abstract fun provideTransferGateway(
        transferGatewayImpl: TransferGatewayImpl
    ): TransferGateway

}
