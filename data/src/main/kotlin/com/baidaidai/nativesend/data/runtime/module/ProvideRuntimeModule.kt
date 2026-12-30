package com.baidaidai.nativesend.data.runtime.module

import com.baidaidai.nativesend.data.runtime.gateway.ForegroundServiceGatewayImpl
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 声明前台服务接口与 Android 服务实现之间的 Hilt 绑定。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideRuntimeModule {

    /**
     * 将前台服务接口绑定到 Android 服务与权限实现。
     *
     * @param foregroundServiceGatewayImpl 提供本地网络权限判断和前台接收服务系统入口的 Android 实现。
     * @return 供进程级运行策略和启用偏好校验使用的前台服务领域接口。
     */
    @Binds
    abstract fun provideForegroundServiceGateway(
        foregroundServiceGatewayImpl: ForegroundServiceGatewayImpl,
    ): ForegroundServiceGateway

}
