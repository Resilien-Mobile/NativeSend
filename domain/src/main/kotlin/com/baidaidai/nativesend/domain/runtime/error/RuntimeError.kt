package com.baidaidai.nativesend.domain.runtime.error

import com.baidaidai.nativesend.domain.error.NativeSendError

data class RuntimeError(
    override val message: String,
    override val cause: Throwable? = null,
    override val title: String = "前台接收服务异常",
) : NativeSendError
