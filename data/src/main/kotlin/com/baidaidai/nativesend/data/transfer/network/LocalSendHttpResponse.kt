package com.baidaidai.nativesend.data.transfer.network

/**
 * LocalSend 协议响应；由 Ktor 适配器写入状态码、内容类型和正文。
 *
 * @property statusCode 服务端需写回的 HTTP 状态码，承载成功、拒绝或失败语义。
 * @property body 已编码的文本正文，错误响应亦通过 JSON message 说明原因。
 * @property contentType 响应 MIME 类型及字符集，缺省使用 UTF-8 JSON。
 */
internal data class LocalSendHttpResponse(
    val statusCode: Int,
    val body: String,
    val contentType: String = "application/json; charset=utf-8",
)

