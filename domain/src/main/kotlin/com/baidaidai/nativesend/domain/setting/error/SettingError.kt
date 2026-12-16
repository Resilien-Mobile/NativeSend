package com.baidaidai.nativesend.domain.setting.error

import com.baidaidai.nativesend.domain.error.NativeSendError

data class SettingError(
    override val message: String,
    override val cause: Throwable? = null,
    override val title: String = "设置保存失败",
) : NativeSendError
