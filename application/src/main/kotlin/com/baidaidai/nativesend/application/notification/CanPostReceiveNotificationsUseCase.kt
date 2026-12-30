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
     * 检查用户启用接收完成提醒所需的系统状态。查询会按需注册完成通知频道，不请求权限或改变开关。
     * 后台接收审批使用独立频道，不能用本结果推断审批通知能否展示。
     *
     * ```kotlin
     * val notificationAvailability = canPostReceiveNotificationsUseCase()
     * ```
     *
     * @return 当前允许发布时为 true，权限或开关未满足时为 false，平台检查失败时返回 [NotificationError]。
     */
    operator fun invoke(): Result<Boolean, NotificationError> = notificationGateway.canPostReceiveNotifications()

}
