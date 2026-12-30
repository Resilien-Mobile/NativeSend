package com.baidaidai.nativesend.core.result

import com.github.michaelbull.result.Result
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching

/**
 * 在异常式平台 API 的边界，将捕获的 Throwable 统一转换为领域失败。
 *
 * @param Value 平台操作成功完成时产生的值类型。
 * @param Failure 调用方所属领域的失败类型，统一承接捕获的原始原因。
 * @param mapError 将平台原始原因包装为领域错误；应只构造错误值，不执行可能再次失败的平台操作。
 * @param block 需要执行的平台操作，可包含挂起调用及资源清理。
 * @return 操作成功值或包装后的领域错误，不按异常类型增加重新抛出分支。
 */
inline fun <Value, Failure> catchingResult(
    mapError: (Throwable) -> Failure,
    block: () -> Value,
): Result<Value, Failure> = runCatching(block = block)
    .mapError { error ->

        mapError(error)

    }
