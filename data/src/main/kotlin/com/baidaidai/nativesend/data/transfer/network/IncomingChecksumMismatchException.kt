package com.baidaidai.nativesend.data.transfer.network

import java.io.IOException

/**
 * 标记文件 SHA-256 与协商值不一致，供协议响应转换为 HTTP 422。
 *
 * @param message 实际 SHA-256 与协商摘要不一致的说明，由接收失败边界保留并映射 HTTP 422。
 */
internal class IncomingChecksumMismatchException(
    message: String,
) : IOException(message)
