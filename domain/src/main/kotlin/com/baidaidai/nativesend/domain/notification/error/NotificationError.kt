package com.baidaidai.nativesend.domain.notification.error

import com.baidaidai.nativesend.domain.error.NativeSendError

data class NotificationError(
    override val message: String,
    override val cause: Throwable? = null,
    override val title: String = "接收通知失败",
) : NativeSendError
