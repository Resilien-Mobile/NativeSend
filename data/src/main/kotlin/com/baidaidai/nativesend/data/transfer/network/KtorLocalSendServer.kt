package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.getOrElse
import com.github.michaelbull.result.onErr
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respondText
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import io.ktor.utils.io.jvm.javaio.toInputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 承载 HTTP 监听及 HTTP 请求资源，将协议路由交给外部接收处理器。
 *
 * @param port HTTP 监听端口，绑定所有 IPv4 网卡，调用方负责提供有效且可用的端口。
 * @param handleRequest 在 I/O 调度器处理协议请求的挂起回调；正文仅在回调期间有效，返回要发给对端的完整响应。
 * @param reportError 上报处理、关闭正文或发送响应失败的领域回调，不把错误塞入传输状态。
 */
internal class KtorLocalSendServer(
    port: Int,
    handleRequest: suspend (LocalSendHttpRequest) -> LocalSendHttpResponse,
    reportError: (TransferError) -> Unit,
) {

    // 协议路由与运行时事件
    private val routeProtocolRequest = handleRequest
    private val reportTransferFailure = reportError

    // 监听器生命周期
    private val listenPort = port
    private var httpApplicationServer: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>? = null

    // HTTP 监听启动与停止
    /**
     * 绑定本机 HTTP 端口并启动 Ktor 监听；重复启动复用现有监听器，失败时回收已分配的服务资源。
     *
     * @return 已启动或成功启动时为 Ok；端口绑定等失败时为 Err，并尝试释放启动中分配的服务资源。
     */
    @Synchronized
    fun start(): Result<Unit, TransferError> {

        if (httpApplicationServer != null) return Ok(value = Unit)
        return catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法启动局域网服务：${error.localizedMessage ?: "请检查端口是否可用"}",
                    cause = error,
                )

            },
        ) {

            val httpListener = embeddedServer(
                factory = CIO,
                configure = {

                    // 允许监听器在前后台切换后重新绑定端口，审批超时由接收会话控制。
                    reuseAddress = true
                    connectionIdleTimeoutSeconds = 300
                    connector {

                        host = "0.0.0.0"
                        port = listenPort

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
            // 启动过程中抛出取消异常时也必须关闭尚未移交给引擎的监听器。
            try {

                httpListener.start(wait = false)
                httpApplicationServer = httpListener

            } finally {

                if (httpApplicationServer !== httpListener) {

                    stopHttpListener(httpListener = httpListener)
                        .onErr { cleanupError ->

                            reportTransferFailure(cleanupError)

                        }

                }

            }

        }

    }

    /**
     * 停止 HTTP 监听并等待请求结束，释放监听器引用；停止失败返回传输领域错误。
     *
     * @return 尚未启动或监听器成功停止时为 Ok；停止失败时为 Err，引用先清空以免重复持有已退出资源。
     */
    @Synchronized
    fun stop(): Result<Unit, TransferError> {

        val httpListener = httpApplicationServer ?: return Ok(value = Unit)
        httpApplicationServer = null
        return stopHttpListener(httpListener = httpListener)

    }

    /**
     * 统一释放启动中或运行中的监听器，停止等待最多五秒。
     *
     * @param httpListener 正常关闭或启动失败后由当前调用方独占的监听器。
     * @return 正常关闭为 Ok，平台关闭失败为保留根因的传输错误。
     */
    private fun stopHttpListener(
        httpListener: EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration>,
    ): Result<Unit, TransferError> = catchingResult(
        mapError = { error ->

            TransferError(
                message = "无法停止局域网服务：${error.localizedMessage ?: "请重新打开应用"}",
                cause = error,
            )

        },
    ) {

        httpListener.stop(
            gracePeriodMillis = 0,
            timeoutMillis = 5_000,
        )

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
                try {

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

                } finally {

                    // 响应可能已经对应已提交的文件，单独上报关闭失败，避免让发送方重复上传。
                    catchingResult(
                        mapError = { error ->

                            TransferError(
                                message = "无法关闭局域网请求连接",
                                cause = error,
                            )

                        },
                    ) {

                        inputStream.close()

                    }
                        .onErr { cleanupError ->

                            reportTransferFailure(cleanupError)

                        }

                }

            }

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
