package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.fold
import com.github.michaelbull.result.getOrElse
import com.github.michaelbull.result.onErr
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.engine.sslConnector
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respondText
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.jvm.javaio.toInputStream
import java.io.InputStream
import java.util.Locale
import javax.net.ssl.SSLContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 承载 HTTPS 监听及 HTTP 请求资源，将协议路由交给外部接收处理器。
 *
 * @param port HTTPS 监听端口，绑定所有 IPv4 网卡，调用方负责提供有效且可用的端口。
 * @param identity 本机私钥库及证书，提供 Netty SSL 连接器使用的独立密码副本。
 * @param handleRequest 在 I/O 调度器处理协议请求的挂起回调；正文仅在回调期间有效，返回要发给对端的完整响应。
 * @param reportError 上报处理、关闭正文或发送响应失败的领域回调，不把错误塞入传输状态。
 */
internal class KtorLocalSendServer(
    port: Int,
    identity: LocalIdentity,
    handleRequest: suspend (LocalSendHttpRequest) -> LocalSendHttpResponse,
    reportError: (TransferError) -> Unit,
) {

    // 协议路由与运行时事件
    private val localIdentity = identity
    private val routeProtocolRequest = handleRequest
    private val reportTransferFailure = reportError

    // 监听器生命周期
    private val listenPort = port
    private var httpsApplicationServer: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null

    // HTTPS 监听启动与停止
    /**
     * 绑定本机 HTTPS 端口并启动 Ktor 监听；重复启动复用现有监听器，失败时回收已分配的服务资源。
     *
     * @return 已启动或成功启动时为 Ok；绑定、TLS 配置等失败时为 Err，并尝试释放启动中分配的服务资源。
     */
    @Synchronized
    fun start(): Result<Unit, TransferError> {

        if (httpsApplicationServer != null) return Ok(value = Unit)
        var startingHttpsServer: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null
        return catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法启动局域网服务：${error.localizedMessage ?: "请检查端口是否可用"}",
                    cause = error,
                )

            },
        ) {

            val httpsListener = embeddedServer(
                factory = Netty,
                configure = {

                    connectionGroupSize = 1
                    workerGroupSize = 2
                    callGroupSize = 2
                    enableHttp2 = false
                    requestReadTimeoutSeconds = 300
                    responseWriteTimeoutSeconds = 300
                    maxChunkSize = 65_536
                    sslConnector(
                        keyStore = localIdentity.keyStore,
                        keyAlias = "localsend",
                        keyStorePassword = {

                            localIdentity.keyStorePassword.copyOf()

                        },
                        privateKeyPassword = {

                            localIdentity.keyStorePassword.copyOf()

                        },
                    ) {

                        host = "0.0.0.0"
                        port = listenPort
                        enabledProtocols = SSLContext
                            .getDefault()
                            .supportedSSLParameters
                            .protocols
                            .filter {

                                it == "TLSv1.2" || it == "TLSv1.3"

                            }

                    }

                },
                module = {

                    routing {

                        route(path = "/{path...}") {

                            handle {

                                serveLocalSendHttpRequest(applicationCall = call)

                            }

                        }

                    }

                },
            )
            startingHttpsServer = httpsListener
            httpsListener.start(wait = false)
            httpsApplicationServer = httpsListener
            Unit

        }
            .onErr { failure ->

                catchingResult(
                    mapError = { error ->

                        error

                    },
                ) {

                    startingHttpsServer?.stop(
                        gracePeriodMillis = 0,
                        timeoutMillis = 5_000,
                    )

                }
                    .onErr { cleanupError ->

                        failure.cause?.addSuppressed(cleanupError)

                    }

            }

    }

    /**
     * 停止 HTTPS 监听并等待请求结束，释放监听器引用；停止失败返回传输领域错误。
     *
     * @return 尚未启动或监听器成功停止时为 Ok；停止失败时为 Err，引用先清空以免重复持有已退出资源。
     */
    @Synchronized
    fun stop(): Result<Unit, TransferError> {

        val httpsListener = httpsApplicationServer ?: return Ok(value = Unit)
        httpsApplicationServer = null
        return catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法停止局域网服务：${error.localizedMessage ?: "请重新打开应用"}",
                    cause = error,
                )

            },
        ) {

            httpsListener.stop(
                gracePeriodMillis = 0,
                timeoutMillis = 5_000,
            )

        }

    }

    // HTTP 适配与请求资源
    /**
     * 将 Ktor 请求转换为流式协议请求，执行外部路由并写回响应，同时关闭正文资源和保留清理错误。
     *
     * @param applicationCall Ktor 当前请求及响应上下文；转换为流式协议请求后关闭正文流，再写回状态和正文，失败独立上报。
     */
    private suspend fun serveLocalSendHttpRequest(
        applicationCall: ApplicationCall
    ) {

        var requestBodyInputStream: InputStream? = null
        val protocolResponseResult = catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法处理局域网请求：${error.localizedMessage ?: "请求处理失败"}",
                    cause = error,
                )

            },
        ) {

            withContext(context = Dispatchers.IO) {

                // Ktor 已完成 HTTP 分块解码，文件内容保持流式读取。
                val inputStream = applicationCall
                    .receiveChannel()
                    .toInputStream(parent = currentCoroutineContext()[Job])
                requestBodyInputStream = inputStream
                routeProtocolRequest(
                    LocalSendHttpRequest(
                        method = applicationCall.request.local.method.value,
                        uri = applicationCall.request.local.uri.substringBefore('?'),
                        remoteIpAddress = applicationCall.request.local.remoteAddress,
                        headers = applicationCall.request.headers
                            .entries()
                            .associate { (name, values) ->

                                name.lowercase(Locale.ROOT) to values.first()

                            },
                        parameters = applicationCall.request.queryParameters
                            .entries()
                            .associate { (name, values) ->

                                name to values

                            },
                        inputStream = inputStream,
                    ),
                )

            }

        }
        catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法关闭局域网请求连接",
                    cause = error,
                )

            },
        ) {

            requestBodyInputStream?.close()

        }
            .onErr { cleanupFailure ->

                protocolResponseResult.fold(
                    success = {

                        reportTransferFailure(cleanupFailure)

                    },
                    failure = { failure ->

                        cleanupFailure.cause?.let {

                            failure.cause?.addSuppressed(it)

                        }

                    },
                )

            }
        val protocolResponse = protocolResponseResult.getOrElse { failure ->

            reportTransferFailure(failure)
            LocalSendHttpResponse(
                statusCode = 500,
                body = JSONObject()
                    .put(
                        "message",
                        failure.message,
                    )
                    .toString(),
            )

        }
        catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法发送局域网响应：${error.localizedMessage ?: "连接已关闭"}",
                    cause = error,
                )

            },
        ) {

            applicationCall.response.headers.append(
                HttpHeaders.Connection,
                "close",
            )
            applicationCall.respondText(
                text = protocolResponse.body,
                contentType = ContentType.parse(value = protocolResponse.contentType),
                status = HttpStatusCode.fromValue(value = protocolResponse.statusCode),
            )

        }
            .onErr { failure ->

                reportTransferFailure(failure)

            }

    }

}
