package com.baidaidai.nativesend.data.transfer.network

import java.io.IOException

/**
 * 标记接收内容与声明长度不一致，供协议响应转换为 HTTP 400。
 *
 * @param message 声明长度、实际字节数或传输编码不符合协议的具体原因，写入边界保留后由接收端映射 HTTP 400。
 */
internal class IncomingBodyFormatException(
    message: String,
) : IOException(message)
