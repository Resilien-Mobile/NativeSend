package com.baidaidai.nativesend.core.result

import com.github.michaelbull.result.Result
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching

/** 在异常式平台 API 的边界，将捕获的 Throwable 统一转换为领域失败。 */
inline fun <Value, Failure> catchingResult(
    mapError: (Throwable) -> Failure,
    block: () -> Value,
): Result<Value, Failure> = runCatching(block = block)
    .mapError { error -> mapError(error) }
