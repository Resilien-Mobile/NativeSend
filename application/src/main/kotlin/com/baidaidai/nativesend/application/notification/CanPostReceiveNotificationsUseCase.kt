package com.baidaidai.nativesend.application.notification

import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import javax.inject.Inject

class CanPostReceiveNotificationsUseCase @Inject constructor(
    private val gateway: NotificationGateway,
) {
    operator fun invoke() = gateway.canPostReceiveNotifications()
}
