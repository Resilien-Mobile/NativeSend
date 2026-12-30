package com.baidaidai.nativesend.core.result

import com.github.michaelbull.result.Result
import com.github.michaelbull.result.mapError
import com.github.michaelbull.result.runCatching
import com.github.michaelbull.result.throwIf
import kotlinx.coroutines.CancellationException

/**
 * 在平台适配边界将可恢复异常转换为领域失败。协程取消和 JVM 严重错误继续传播，
 * 资源所有者应使用 use 或 finally 清理资源，不能只依赖失败回调。
 *
 * ```
 * catchingResult(mapError = { cause -> FileError(message = "无法读取文件", cause = cause) }) {
 *     file.readText()
 * }
 * ```
 *
 * @param Value 平台操作成功时的值类型。
 * @param Failure 调用方定义的领域错误类型。
 * @param mapError 保留原始原因的纯映射，不应再次访问平台资源。
 * @param block 在调用方的协程和线程中执行的操作。
 * @return 成功值，或由可恢复异常映射得到的领域错误。
 */
inline fun <Value, Failure> catchingResult(
    mapError: (Throwable) -> Failure,
    block: () -> Value,
): Result<Value, Failure> = runCatching(block = block)
    .throwIf { cause ->

        cause is CancellationException || cause !is Exception

    }
    .mapError(transform = mapError)
