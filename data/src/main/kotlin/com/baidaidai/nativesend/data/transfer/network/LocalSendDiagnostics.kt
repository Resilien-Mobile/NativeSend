package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.data.diagnostic.repository.InMemoryDiagnosticLogRepository
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import java.io.FileNotFoundException
import java.io.IOException
import java.net.BindException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import org.json.JSONException

/**
 * 将网络结果转换为可复制的本地诊断摘要。只记录固定操作名、状态码和计数。
 * 不读取请求正文、用户输入、设备标识、文件名或异常文本。
 *
 * @property repository 网络引擎与设置页共享的进程内日志。
 */
internal class LocalSendDiagnostics @Inject constructor(
    private val repository: InMemoryDiagnosticLogRepository,
) {

    // 发现与注册
    /** 仅记录发现适配器实际拿到的链路条件，不输出网卡地址或代理配置。 */
    fun recordDiscoveryNetwork(
        network: LocalSendDiscoveryNetwork?,
        multicastListenerCount: Int,
    ) {

        val httpDiscovery = when {

            network?.wifiRoute == null -> "无可用 Wi-Fi 网段"
            network.wifiRoute.isBlocked && network.localProxy == null -> "Wi-Fi 直连受限，无可用本地代理"
            network.useSystemRoute -> "系统路由"
            network.localProxy != null -> "VPN 本地代理"
            else -> "Wi-Fi 直连"

        }
        repository.record(
            level = if (network?.wifiRoute?.isBlocked == true && network.localProxy == null) {

                DiagnosticLogLevel.Warning

            } else {

                DiagnosticLogLevel.Info

            },
            message = "设备发现 · UDP 监听 ${multicastListenerCount} 个端口，HTTP 发现 · $httpDiscovery",
        )

    }

    /** 一轮只报告汇总，避免把每个未响应的候选地址当成连接失败。 */
    fun recordDiscoveryResult(
        verifiedPeerCount: Int,
        nearbyPeerCount: Int,
    ) = repository.record(
        level = DiagnosticLogLevel.Debug,
        message = "HTTP 发现完成 · 核验 $verifiedPeerCount 台，附近共 $nearbyPeerCount 台设备",
    )

    /** 读取路径类型，不记录代理端点、设备名或地址。 */
    fun recordSendingRoute(
        route: LocalSendHttpRoute,
        itemCount: Int,
    ) {

        val routeLabel = when {

            route.openProxyConnection != null -> "VPN 本地代理"
            route.wifiRoute != null -> "Wi-Fi 直连"
            else -> "系统路由"

        }
        repository.record(
            level = DiagnosticLogLevel.Info,
            message = "开始发送 · $itemCount 个项目 · $routeLabel",
        )

    }

    // HTTP 收发
    /** 只接受已知协议操作，未知路径、查询参数、请求头和对端返回的正文均不进入日志。 */
    fun recordIncomingResponse(
        routeName: String,
        statusCode: Int,
    ) {

        val operation = when (routeName) {

            "register" -> "收到设备注册"
            "prepare-upload" -> if (statusCode == 204) "已保存内联文本" else "接收协商"
            "upload" -> if (statusCode in 200..299) "已保存收到的文件" else "接收文件"
            "cancel" -> "对端请求取消传输"
            else -> return

        }
        recordHttpStatus(
            operation = operation,
            statusCode = statusCode,
        )

    }

    /** 诊断协商与上传结果，4xx 表示请求未被接受，5xx 表示服务处理失败。 */
    fun recordHttpStatus(
        operation: String,
        statusCode: Int,
    ) {

        val level = when (statusCode) {

            in 200..299 -> DiagnosticLogLevel.Info
            in 400..499 -> DiagnosticLogLevel.Warning
            else -> DiagnosticLogLevel.Error

        }
        val reason = when (statusCode) {

            400 -> " · 请求格式有误"
            401 -> " · 需要验证"
            403 -> " · 请求被拒绝"
            409 -> " · 会话冲突"
            422 -> " · 校验失败"
            else -> ""

        }
        repository.record(
            level = level,
            message = "$operation · HTTP $statusCode$reason",
        )

    }

    // 失败分类
    /** 业务提示和异常消息可能包含地址、令牌或文件名，只按类型生成排查线索。 */
    fun recordFailure(
        operation: String,
        error: TransferError,
        level: DiagnosticLogLevel = DiagnosticLogLevel.Error,
    ) {

        val reason = when (error.cause) {

            is BindException -> "端口绑定失败"
            is SocketTimeoutException -> "连接或读取超时"
            is NoRouteToHostException -> "目标不可达"
            is ConnectException -> "无法建立连接"
            is UnknownHostException -> "地址解析失败"
            is SocketException -> "网络连接异常"
            is SecurityException -> "系统拒绝访问"
            is FileNotFoundException -> "文件不可用"
            is IncomingChecksumMismatchException -> "文件校验失败"
            is IncomingBodyFormatException, is JSONException -> "协议格式异常"
            is IOException -> "读写异常"
            else -> null

        }
        repository.record(
            level = level,
            message = if (reason == null) operation else "$operation · $reason",
        )

    }

    /** 记录固定的本机事件摘要，禁止传入协议数据和用户提供的文本。 */
    fun recordEvent(
        message: String,
        level: DiagnosticLogLevel = DiagnosticLogLevel.Info,
    ) = repository.record(
        level = level,
        message = message,
    )

}
