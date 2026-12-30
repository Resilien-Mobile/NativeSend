package com.baidaidai.nativesend.data.transfer.network

import java.io.InputStream

/**
 * Ktor 解码后的协议请求；来源地址取真实连接，输入流只承载正文而不含 HTTP 分块头。
 *
 * @property method 连接使用的 HTTP 方法文本，路由只接受协议定义的方法。
 * @property uri 去掉查询字符串后的请求路径，用于匹配 LocalSend v2 接口。
 * @property remoteIpAddress 实际 TCP 连接来源地址，授权不信任远端正文声明的 IP。
 * @property headers 按小写名称索引的首个请求头值，用于正文长度和编码校验。
 * @property parameters 按名称索引的查询值列表，协议读取所需字段的首个非空白值。
 * @property inputStream Ktor 已去除 HTTP 分块头的正文流，协议处理时读取，由服务端适配器最终关闭。
 */
internal data class LocalSendHttpRequest(
    val method: String,
    val uri: String,
    val remoteIpAddress: String,
    val headers: Map<String, String>,
    val parameters: Map<String, List<String>>,
    val inputStream: InputStream,
)

