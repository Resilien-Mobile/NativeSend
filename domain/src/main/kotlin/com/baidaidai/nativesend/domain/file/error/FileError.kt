package com.baidaidai.nativesend.domain.file.error

import com.baidaidai.nativesend.domain.error.NativeSendError

data class FileError(
    override val message: String,
    override val cause: Throwable? = null,
    override val title: String = "文件操作失败",
) : NativeSendError
