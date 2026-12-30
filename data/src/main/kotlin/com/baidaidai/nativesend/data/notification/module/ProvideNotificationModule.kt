package com.baidaidai.nativesend.data.notification.module

import com.baidaidai.nativesend.data.notification.gateway.NotificationGatewayImpl
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 声明接收完成通知接口与 Android 通知实现之间的 Hilt 绑定。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideNotificationModule {

    /**
     * 将通知接口绑定到 Android 通知实现，供接收完成事件调用。
     *
     * @param notificationGatewayImpl 负责通知频道注册、系统授权检查和接收完成通知发布的 Android 实现。
     * @return 供接收事件及设置能力检查使用的通知领域接口。
     */
    @Binds
    abstract fun provideNotificationGateway(
        notificationGatewayImpl: NotificationGatewayImpl
    ): NotificationGateway

}
