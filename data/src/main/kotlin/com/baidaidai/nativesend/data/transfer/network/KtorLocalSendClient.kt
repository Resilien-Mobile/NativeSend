package com.baidaidai.nativesend.data.transfer.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareRequest
import io.ktor.client.statement.HttpResponse
import io.ktor.http.URLProtocol
import java.io.Closeable
import kotlinx.coroutines.cancel

private const val CONNECTION_TIMEOUT_MILLIS = 5_000
private const val SOCKET_TIMEOUT_MILLIS = 90_000

/**
 * LocalSend 的 Android HTTP 客户端。禁止自动重定向，确保文件正文和会话令牌只发往选定设备。
 * 同一轮监听复用一个客户端，独立撤销请求由调用方通过 use 管理。
 *
 * @property wifiRoute 指定时仅允许向选定 Wi-Fi 网段发送，默认使用系统路由。
 */
internal class KtorLocalSendClient(
    val wifiRoute: LocalSendWifiRoute? = null,
) : Closeable {

    // 传输总时长不设上限，连接和无数据活动的超时分别限制。
    private val wifiEngine = wifiRoute?.let { route ->

        WifiLocalSendClientEngine(openConnection = route::openConnection)

    }
    private val httpClient = if (wifiEngine == null) {

        HttpClient(engineFactory = Android) {

            configureLocalSendRequests()
            engine {

                connectTimeout = CONNECTION_TIMEOUT_MILLIS
                socketTimeout = SOCKET_TIMEOUT_MILLIS

            }

        }

    } else {

        HttpClient(engine = wifiEngine) {

            configureLocalSendRequests()

        }

    }

    /** 两种路由共用响应处理、超时和重定向策略，避免会话凭据离开选定设备。 */
    private fun HttpClientConfig<*>.configureLocalSendRequests() {

        expectSuccess = false
        followRedirects = false
        install(plugin = HttpTimeout) {

            connectTimeoutMillis = CONNECTION_TIMEOUT_MILLIS.toLong()
            socketTimeoutMillis = SOCKET_TIMEOUT_MILLIS.toLong()
            requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS

        }

    }

    // HTTP 请求与响应所有权
    /**
     * 普通传输与独立撤销共用该入口，只发出明确指向 HTTP 的请求。
     *
     * @param ResponseValue 响应回调读取并返回的结果类型。
     * @param httpRequest 已配置好设备地址、端口和受控路由的 LocalSend 请求。
     * @param readResponse 在响应有效期间消费状态或正文，不将响应流带出作用域。
     * @return 回调返回值。请求失败由传输层转换为领域错误，协程取消继续传播。
     */
    suspend fun <ResponseValue> execute(
        httpRequest: HttpRequestBuilder,
        readResponse: suspend (HttpResponse) -> ResponseValue,
    ): ResponseValue {

        require(httpRequest.url.protocol == URLProtocol.HTTP) {

            "当前版本仅支持 HTTP 传输"

        }
        return httpClient
            .prepareRequest(builder = httpRequest)
            .execute { httpResponse ->

                readResponse(httpResponse)

            }

    }

    // 客户端资源释放
    /** 先取消在途请求，再释放引擎；临时客户端由 use 关闭，共享客户端由传输层关闭。 */
    override fun close() {

        try {

            httpClient.coroutineContext.cancel()

        } finally {

            try {

                httpClient.close()

            } finally {

                // Ktor 仅代管工厂创建的引擎，直连引擎实例由本客户端释放。
                wifiEngine?.close()

            }

        }

    }

}
