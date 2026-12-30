package com.baidaidai.nativesend.data.transfer.network

import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineCapability
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.convertLongTimeoutToIntWithInfiniteAsZero
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.forEachHeader
import io.ktor.http.HeadersImpl
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.content.OutgoingContent
import io.ktor.http.supportsRequestBody
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import io.ktor.utils.io.streams.asByteWriteChannel
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job

/**
 * 在选定的 Wi-Fi 网络上执行 LocalSend 请求，沿用 Ktor 的请求生命周期和流式正文。
 * 仅处理设备注册、发送协商、文件上传及撤销。网络不可用时将失败交给传输层，不切换到默认网络。
 *
 * @param openConnection 校验局域网目标并通过 Android Network 打开尚未连接的 HTTP 连接。
 */
@OptIn(InternalAPI::class)
internal class WifiLocalSendClientEngine(
    private val openConnection: (URL) -> HttpURLConnection,
) : HttpClientEngineBase(engineName = "NativeSend-WiFi") {

    // 请求总时限由 Ktor 插件控制，平台连接负责连接与读取超时。
    override val config = HttpClientEngineConfig()
    override val supportedCapabilities: Set<HttpClientEngineCapability<*>> = setOf(HttpTimeoutCapability)

    /**
     * 将连接交给本次 Ktor 调用，取消时立即断开，正常完成时保留到响应消费结束。
     *
     * @param data 已完成正文转换和超时配置的 LocalSend HTTP 请求。
     * @return 供传输层按需读取的响应。网络与正文错误由请求边界转换，协程取消继续传播。
     */
    @OptIn(InternalCoroutinesApi::class)
    override suspend fun execute(
        data: HttpRequestData,
    ): HttpResponseData {

        require(data.url.protocol == URLProtocol.HTTP) { "仅支持 HTTP 局域网传输" }
        val requestContext = callContext()
        val requestTime = GMTDate()
        // 代理只属于这一次已选路的 HTTP 请求，与同客户端上的其他并发传输隔离。
        val openRequestConnection = data.attributes.getOrNull(vpnProxyConnectionKey) ?: openConnection
        val connection = openRequestConnection(URL(data.url.toString()))

        // 等到阻塞读写结束才断开会拖延取消。提前注册到调用 Job，覆盖连接和发送阶段。
        val releaseConnection = requestContext.job.invokeOnCompletion(onCancelling = true) {

            connection.disconnect()

        }
        var isResponseReady = false
        try {

            requestContext.ensureActive()
            connection.configureRequest(request = data)
            if (data.method.supportsRequestBody) {

                connection.writeRequestBody(content = data.body)

            }
            val status = HttpStatusCode.fromValue(value = connection.responseCode)
            val response = HttpResponseData(
                statusCode = status,
                requestTime = requestTime,
                headers = HeadersImpl(
                    values = connection.headerFields.filterKeys { headerName -> !headerName.isNullOrBlank() },
                ),
                version = HttpProtocolVersion.HTTP_1_1,
                body = connection.openResponseBody(
                    status = status,
                    requestContext = requestContext,
                ),
                callContext = requestContext,
            )
            isResponseReady = true
            return response

        } finally {

            // 响应尚未交给 Ktor 就失败时，不能依赖响应清理回调。
            if (!isResponseReady) {

                releaseConnection.dispose()
                connection.disconnect()
                requestContext.ensureActive()

            }

        }

    }

    /**
     * 合并 Ktor 请求头和正文类型，禁止跟随重定向离开已校验的局域网目标。
     *
     * @param request 本次请求的方法、请求头和超时配置。正文长度由流式写入模式设置。
     */
    private fun HttpURLConnection.configureRequest(
        request: HttpRequestData,
    ) {

        val timeouts = request.getCapabilityOrNull(key = HttpTimeoutCapability)
        val requestLimit = timeouts?.requestTimeoutMillis ?: HttpTimeoutConfig.INFINITE_TIMEOUT_MS
        connectTimeout = convertLongTimeoutToIntWithInfiniteAsZero(
            timeout = minOf(timeouts?.connectTimeoutMillis ?: 5_000L, requestLimit),
        )
        readTimeout = convertLongTimeoutToIntWithInfiniteAsZero(
            timeout = timeouts?.socketTimeoutMillis ?: 90_000L,
        )
        requestMethod = request.method.value
        instanceFollowRedirects = false
        useCaches = false
        request.forEachHeader { name, value ->

            if (name != HttpHeaders.ContentLength && !name.equals(HttpHeaders.TransferEncoding, ignoreCase = true)) {

                addRequestProperty(name, value)

            }

        }

    }

    /**
     * 用固定长度流发送 JSON、文件或空的撤销请求，避免平台先将整个文件缓存在内存。
     *
     * @param content LocalSend 已知长度的请求体。文件写入沿用原有的进度发布和取消检查。
     */
    private suspend fun HttpURLConnection.writeRequestBody(
        content: OutgoingContent,
    ) {

        val length = requireNotNull(content.contentLength) { "局域网请求缺少正文长度" }
        doOutput = true
        setFixedLengthStreamingMode(length)
        outputStream.use { output ->

            when (content) {

                is OutgoingContent.NoContent -> {

                    Unit

                }
                is OutgoingContent.ByteArrayContent -> {

                    output.write(content.bytes())

                }
                is OutgoingContent.WriteChannelContent -> {

                    val uploadChannel = output.asByteWriteChannel()
                    content.writeTo(channel = uploadChannel)
                    uploadChannel.flushAndClose()

                }
                else -> {

                    error("不支持的局域网请求正文")

                }

            }

        }

    }

    /**
     * 在调用作用域内按需读取响应，保留传输层对协议元数据的大小限制。
     *
     * @param status 对端响应状态，204 无正文，错误响应只访问错误流。
     * @param requestContext Ktor 调用上下文，取消时一并关闭响应流。
     * @return 可在本次调用内消费的通道，没有正文时返回空通道。
     */
    private fun HttpURLConnection.openResponseBody(
        status: HttpStatusCode,
        requestContext: CoroutineContext,
    ): ByteReadChannel {

        if (status == HttpStatusCode.NoContent || status == HttpStatusCode.NotModified) return ByteReadChannel.Empty
        val responseStream = if (status.value >= 400) errorStream else inputStream
        return responseStream?.toByteReadChannel(context = requestContext) ?: ByteReadChannel.Empty

    }

}
