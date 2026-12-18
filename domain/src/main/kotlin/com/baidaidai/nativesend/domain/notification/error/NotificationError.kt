package com.baidaidai.nativesend.domain.notification.error

import com.baidaidai.nativesend.domain.error.NativeSendError

/**
 * 接收审批、完成通知能力检查及通知发布或恢复失败。
 *
 * @property message 可直接向用户解释失败原因的说明，必要时包含平台错误详情。
 * @property cause 导致失败的原始平台或底层异常；业务校验失败时可为空。
 * @property title 强制确认错误弹窗所展示的标题，默认使用所属领域的操作名称。
 */
data class NotificationError(
    override val message: String,
    override val cause: Throwable? = null,
    override val title: String = "接收通知失败",
) : NativeSendError
