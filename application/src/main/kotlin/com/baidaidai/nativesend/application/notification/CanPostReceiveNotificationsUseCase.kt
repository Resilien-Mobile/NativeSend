package com.baidaidai.nativesend.application.notification

import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.github.michaelbull.result.Result
import javax.inject.Inject

class CanPostReceiveNotificationsUseCase @Inject constructor(
    private val notificationGateway: NotificationGateway,
) {
    operator fun invoke(): Result<Boolean, NotificationError> = notificationGateway.canPostReceiveNotifications()
}
