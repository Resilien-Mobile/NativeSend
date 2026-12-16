package com.baidaidai.nativesend.core.result

import com.github.michaelbull.result.Result
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import com.github.michaelbull.result.throwIf
import kotlin.coroutines.cancellation.CancellationException

/** 在异常式平台 API 的边界转换结果，保留协程取消和不可恢复错误。 */
inline fun <Value, Failure> catchingResult(
    mapError: (Throwable) -> Failure,
    block: () -> Value,
): Result<Value, Failure> = runCatching(block = block)
    .throwIf { error -> error is CancellationException || error is Error }
    .mapError { error -> mapError(error) }
