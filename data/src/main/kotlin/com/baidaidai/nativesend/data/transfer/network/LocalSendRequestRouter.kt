package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.getOrElse
import org.json.JSONException

/**
 * 将 LocalSend HTTP 路由分派给设备信息编解码器和接收协调器。
 *
 * @param protocolCodec 读取设备 JSON、生成本机信息及统一协议响应。
 * @param transferReceiver 处理协商、正文上传和远端取消等接收会话接口。
 * @param transferStateStore 保存注册设备并发布路由处理失败的独立领域事件。
 * @param diagnostics 只记录脱敏后的网络事件，不收集请求正文或异常文本。
 */
internal class LocalSendRequestRouter(
    private val diagnostics: LocalSendDiagnostics,
    private val protocolCodec: LocalSendProtocolCodec,
    private val transferReceiver: LocalSendTransferReceiver,
    private val transferStateStore: LocalSendTransferStateStore,
) {

    // LocalSend 路由分派
    /**
     * 统一处理协议路由和异常响应，平台失败转换成独立的领域错误事件。
     *
     * @param httpRequest Ktor 适配后的 LocalSend 请求，包含方法、路径、来源、查询参数和仍可读取的正文流。
     * @return 对应路由的协议响应；未知接口为 404，输入异常为 400，其他异常为 500，并独立上报领域失败。
     */
    suspend fun routeRequest(
        httpRequest: LocalSendHttpRequest
    ): LocalSendHttpResponse = catchingResult(mapError = ::createRequestFailureResponse) {

        val routeName = httpRequest.uri.removePrefix(prefix = "/api/localsend/v2/")
        when {

            httpRequest.method == "GET" && routeName == "info" -> {

                protocolCodec.createJsonResponse(
                    statusCode = 200,
                    responseBody = protocolCodec.createLocalDeviceInfo(),
                )

            }
            httpRequest.method == "POST" && routeName == "register" -> {

                registerRequestingPeer(httpRequest = httpRequest)

            }
            httpRequest.method == "POST" && routeName == "prepare-upload" -> {

                transferReceiver.prepareIncomingTransfer(httpRequest = httpRequest)

            }
            httpRequest.method == "POST" && routeName == "upload" -> {

                transferReceiver.receiveUploadedFile(httpRequest = httpRequest)

            }
            httpRequest.method == "POST" && routeName == "cancel" -> {

                transferReceiver.cancelIncomingTransferRequest(httpRequest = httpRequest)

            }
            else -> {

                protocolCodec.createErrorResponse(
                    statusCode = 404,
                    errorMessage = "接口不存在",
                )

            }

        }
            .also { response ->

                if (httpRequest.method == "POST") {

                    diagnostics.recordIncomingResponse(
                        routeName = routeName,
                        statusCode = response.statusCode,
                    )

                }

            }

    }
        .getOrElse { failureResponse ->

            failureResponse

        }

    // 设备注册交换
    /**
     * 记录从真实连接地址发来的设备信息，并返回本机设备信息完成双向发现。
     *
     * @param httpRequest register 请求；设备 JSON 来自正文，设备地址使用真实连接来源。
     * @return 记住非本机设备后返回含本机最新身份的 200 JSON 响应，完成双向设备发现。
     */
    private fun registerRequestingPeer(
        httpRequest: LocalSendHttpRequest
    ): LocalSendHttpResponse {

        val deviceInfo = protocolCodec.readRequestJson(httpRequest = httpRequest)
        // 对端的回连端口可能只接受加密连接。返回本机信息，但不将它作为可发送目标。
        if (protocolCodec.supportsHttp(deviceInfo = deviceInfo)) {

            val requestingPeer = protocolCodec.decodePeerInfo(
                deviceInfo = deviceInfo,
                remoteIpAddress = httpRequest.remoteIpAddress,
            )
            transferStateStore.rememberDiscoveredPeer(discoveredPeer = requestingPeer)

        }
        return protocolCodec.createJsonResponse(
            statusCode = 200,
            responseBody = protocolCodec.createLocalDeviceInfo(),
        )

    }

    // 请求失败映射与领域事件
    /**
     * 将输入错误转换为 400，其余处理失败转换为 500，并保留原始 cause。
     *
     * @param error 请求路由捕获的原始异常，保留在独立 TransferError 事件中，JSON 错误采用统一提示。
     * @return 非法参数、正文格式和 JSON 错误为 400，其他失败为 500；正文携带可显示的失败消息。
     */
    private fun createRequestFailureResponse(
        error: Throwable
    ): LocalSendHttpResponse {

        val failureMessage = when (error) {

            is JSONException -> {

                "无效 JSON"

            }
            else -> {

                error.message ?: "传输失败"

            }

        }
        transferStateStore.reportTransferError(
            transferError = TransferError(
                message = failureMessage,
                cause = error,
            ),
        )
        val responseStatus = when (error) {

            is IllegalArgumentException,
            is IncomingBodyFormatException,
            is JSONException -> {

                400

            }
            else -> {

                500

            }

        }
        return protocolCodec.createErrorResponse(
            statusCode = responseStatus,
            errorMessage = failureMessage,
        )

    }

}
