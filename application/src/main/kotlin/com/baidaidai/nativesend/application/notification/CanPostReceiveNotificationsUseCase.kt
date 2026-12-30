package com.baidaidai.nativesend.application.notification

import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 检查前确保接收通知频道已注册，再读取系统通知权限及频道状态；失败时返回通知领域错误。
 *
 * @property notificationGateway 检查系统通知授权、应用通知和接收通知频道开关的通知适配接口。
 */
class CanPostReceiveNotificationsUseCase @Inject constructor(
    private val notificationGateway: NotificationGateway,
) {

    /**
     * 检查前确保接收通知频道已注册，再读取系统通知权限及频道状态；失败时返回通知领域错误。
     *
     * @return 当前是否允许发布接收完成通知；平台检查失败时返回通知领域错误。
     */
    operator fun invoke(): Result<Boolean, NotificationError> = notificationGateway.canPostReceiveNotifications()

}
