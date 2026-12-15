package com.baidaidai.nativesend.data.notification.module

import com.baidaidai.nativesend.data.notification.gateway.NotificationGatewayImpl
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideNotificationModule {
    @Binds
    abstract fun provideNotificationGateway(notificationGatewayImpl: NotificationGatewayImpl): NotificationGateway
}
