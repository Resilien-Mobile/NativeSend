package com.baidaidai.nativesend.domain.transfer.error

import com.baidaidai.nativesend.domain.error.NativeSendError

data class TransferError(
    override val message: String,
    override val cause: Throwable? = null,
    override val title: String = "传输失败",
) : NativeSendError
