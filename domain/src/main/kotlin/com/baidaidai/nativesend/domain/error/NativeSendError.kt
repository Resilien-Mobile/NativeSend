package com.baidaidai.nativesend.domain.error

interface NativeSendError {
    val title: String
    val message: String
    val cause: Throwable?
}
