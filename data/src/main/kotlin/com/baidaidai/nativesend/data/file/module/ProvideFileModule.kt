package com.baidaidai.nativesend.data.file.module

import com.baidaidai.nativesend.data.file.gateway.FileGatewayImpl
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 声明文件解析接口与 Android 内容实现之间的 Hilt 绑定。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideFileModule {

    /**
     * 将共享文件解析接口绑定到 Android 内容解析器实现。
     *
     * @param fileGatewayImpl 从系统 URI 读取共享元数据、准备临时文件并清理过期缓存的 Android 实现。
     * @return 供应用层注入的文件解析与共享缓存清理接口。
     */
    @Binds
    abstract fun provideFileGateway(
        fileGatewayImpl: FileGatewayImpl
    ): FileGateway

}
