package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.getOrElse
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 为一轮局域网监听复用 HTTP 客户端，负责设备注册、发送和有界响应读取。
 *
 * @param protocolCodec 生成注册路由、本机设备信息并解码对端返回的信息。
 * @param networkAdapter 根据当前网络和无正文探测结果选择本次主动连接的路径。
 */
internal class LocalSendHttpTransport(
    private val protocolCodec: LocalSendProtocolCodec,
    private val networkAdapter: LocalSendNetworkAdapter,
) {

    // 监听周期持有系统客户端，发现会话在网络变化时单独替换直连客户端。
    @Volatile private var sharedHttpClient: KtorLocalSendClient? = null

    @Volatile private var wifiHttpClient: KtorLocalSendClient? = null

    /** 发现所用的路由和 HTTP 客户端一同发布，不额外维护网络状态。 */
    val wifiRoute: LocalSendWifiRoute?
        get() = wifiHttpClient?.wifiRoute

    /**
     * 主动连接和发送时重新验证可用路径，避免沿用发现阶段的旧代理。
     *
     * @param targetPeer 从公告或手动连接获得的目标设备。
     * @return 选定的路径或设备核验失败。发送方整批复用同一快照。
     */
    suspend fun resolveHttpRoute(
        targetPeer: Peer,
    ): Result<LocalSendHttpRoute, TransferError> = networkAdapter.resolveHttpRoute(
        targetPeer = targetPeer,
        wifiRoute = wifiRoute,
        fetchPeerInfo = { candidateRoute ->

            fetchPeerInfo(
                targetPeer = targetPeer,
                httpRoute = candidateRoute,
            )

        },
    )

    /**
     * 自动发现只读取公开的设备信息。候选地址未运行 LocalSend 是正常情况，不向用户弹出连接错误。
     *
     * @param targetPeer 当前待确认的局域网地址。
     * @param httpRoute 网络适配器为本次查询选定的路径。
     * @return 符合 LocalSend v2 的设备信息，未响应或协议不兼容时返回 null。
     */
    suspend fun findLocalSendPeer(
        targetPeer: Peer,
        httpRoute: LocalSendHttpRoute,
    ): Peer? = fetchPeerInfo(
        targetPeer = targetPeer,
        httpRoute = httpRoute,
        isDiscovery = true,
    )
        .getOrElse { null }

    /**
     * 只读 LocalSend 设备信息，不携带发件人、PIN、文件名或令牌。探测有独立的短超时。
     *
     * @param targetPeer 用户本次选定的地址。
     * @param httpRoute 适配器提供的候选路由。
     * @param isDiscovery 自动发现时缩短超时，并拒绝不是 LocalSend v2 的响应。
     * @return 对方的 HTTP 设备信息，供适配器核对端点与标识。
     */
    private suspend fun fetchPeerInfo(
        targetPeer: Peer,
        httpRoute: LocalSendHttpRoute,
        isDiscovery: Boolean = false,
    ): Result<Peer, TransferError> {

        val infoRequest = HttpRequestBuilder()
            .apply {

                method = HttpMethod.Get
                url(
                    url = protocolCodec.createPeerRouteUrl(
                        targetPeer = targetPeer,
                        routeName = "info",
                    ),
                )
                timeout {

                    connectTimeoutMillis = if (isDiscovery) 600L else 2_000L
                    socketTimeoutMillis = if (isDiscovery) 900L else 3_000L
                    if (isDiscovery) requestTimeoutMillis = 1_200L

                }

            }
        return executePeerRequest(
            httpRoute = httpRoute,
            httpRequest = infoRequest,
        ) { response ->

            decodePeerResponse(
                response = response,
                targetPeer = targetPeer,
                isProxyProbe = httpRoute.openProxyConnection != null,
                isDiscovery = isDiscovery,
            )

        }
            .flatten()

    }

    /**
     * 校验注册和探测共用的响应格式，不根据响应改写用户选择的主机地址。
     *
     * @param response 有效期内的设备信息响应。
     * @param targetPeer 用户选择的地址和默认端口。
     * @param isProxyProbe 仅在代理探测收到网关错误时补充局域网规则提示。
     * @param isDiscovery 未知设备必须主动声明兼容的版本、名称和标识。
     * @return HTTP 设备信息，或保留具体状态码及协议不兼容原因的领域错误。
     */
    private suspend fun decodePeerResponse(
        response: HttpResponse,
        targetPeer: Peer,
        isProxyProbe: Boolean,
        isDiscovery: Boolean = false,
    ): Result<Peer, TransferError> {

        val statusCode = response.status.value
        if (statusCode !in 200..299) {

            val message = when {

                isProxyProbe && statusCode in 502..504 -> {

                    "本地代理返回 $statusCode。请检查设备是否在线及局域网直连规则。"

                }
                isProxyProbe && statusCode == 407 -> {

                    "本地代理要求身份验证，请检查 VPN 的本地代理设置。"

                }
                else -> {

                    "设备返回 $statusCode"

                }

            }
            return Err(error = TransferError(message = message))

        }
        val deviceInfo = readResponseJson(
            httpResponse = response,
            maximumBytes = LOCAL_SEND_DEVICE_INFO_MAX_BYTES,
        )
        if (isDiscovery && !protocolCodec.isLocalSendDeviceInfo(deviceInfo = deviceInfo)) {

            return Err(error = TransferError(message = "未识别到 LocalSend 设备"))

        }
        if (!protocolCodec.supportsHttp(deviceInfo = deviceInfo)) {

            return Err(error = TransferError(message = "仅支持 HTTP 传输，请在对方设备上关闭加密"))

        }
        return Ok(
            value = protocolCodec.decodePeerInfo(
                deviceInfo = deviceInfo,
                remoteIpAddress = targetPeer.ip,
                defaultPort = targetPeer.port,
            ),
        )

    }

    // 手动地址解析与设备注册
    /**
     * 手动输入的设备可用代理探测结果直接加入列表，避免向陌生地址发送本机资料。
     *
     * @param deviceAddress IP、主机名或带 http:// 前缀的地址，允许指定端口。
     * @return 注册成功时返回远端设备；地址无效、使用不兼容协议或连接失败时返回领域错误。
     */
    suspend fun registerPeerByAddress(
        deviceAddress: String,
    ): Result<Peer, TransferError> = withContext(context = Dispatchers.IO) {

        resolveManualPeerAddress(deviceAddress = deviceAddress)
            .andThen { targetPeer ->

                val selectedRoute = resolveHttpRoute(targetPeer = targetPeer)
                    .getOrElse { error -> return@withContext Err(error = error) }
                val verifiedPeer = selectedRoute.verifiedPeer
                if (verifiedPeer != null) {

                    Ok(value = verifiedPeer)

                } else {

                    registerPeerWithDeviceInfo(
                        targetPeer = targetPeer,
                        registrationRoute = selectedRoute,
                    )

                }

            }

    }

    /**
     * 解析主机和显式端口，拒绝凭据、文件路径及查询参数。解析错误不回显用户输入。
     *
     * @param deviceAddress 手动输入的设备地址，缺省协议为 HTTP，缺省端口为 LocalSend 发现端口。
     * @return 仅用于发起注册的设备地址。协议或地址格式不符时在连接前返回错误。
     */
    private fun resolveManualPeerAddress(
        deviceAddress: String,
    ): Result<Peer, TransferError> {

        // 中文输入法可能将地址和端口之间的冒号输入为全角。
        val trimmedAddress = deviceAddress
            .trim()
            .replace(oldChar = '：', newChar = ':')
        if (trimmedAddress.isEmpty()) return Err(error = TransferError(message = "请输入设备 IP 地址或主机名"))
        if (trimmedAddress.startsWith(prefix = "https://", ignoreCase = true)) {

            return Err(error = TransferError(message = "当前版本仅支持 HTTP，无法连接 HTTPS 设备"))

        }
        val addressWithProtocol = when {

            trimmedAddress.contains(other = "://") -> {

                trimmedAddress

            }
            // 裸 IPv6 地址不带端口，指定端口时需使用 [地址]:端口。
            !trimmedAddress.startsWith(prefix = "[") && trimmedAddress.count { it == ':' } > 1 -> {

                "http://[$trimmedAddress]"

            }
            else -> {

                "http://$trimmedAddress"

            }

        }
        val invalidAddress = TransferError(message = "请输入有效的 HTTP 设备地址，可附带端口号")
        val parsedAddress = catchingResult(mapError = { cause -> invalidAddress.copy(cause = cause) }) {

            URI(addressWithProtocol)

        }
            .getOrElse { addressError ->

                return Err(error = addressError)

            }
        val host = parsedAddress.host
        val authority = parsedAddress.rawAuthority ?: return Err(error = invalidAddress)
        val port = if (parsedAddress.port == -1) DEFAULT_LISTEN_PORT else parsedAddress.port
        if (!parsedAddress.scheme.equals(other = "http", ignoreCase = true) ||
            host.isNullOrBlank() || port !in 1..65535 || authority.endsWith(suffix = ":") ||
            parsedAddress.rawUserInfo != null || parsedAddress.rawQuery != null || parsedAddress.rawFragment != null ||
            (!parsedAddress.rawPath.isNullOrEmpty() && parsedAddress.rawPath != "/")
        ) {

            return Err(error = invalidAddress)

        }
        return Ok(
            value = Peer(
                fingerprint = "",
                alias = trimmedAddress,
                ip = host,
                port = port,
            ),
        )

    }

    /**
     * 向选定地址发送设备信息，使用协议返回的设备标识更新发现结果。
     *
     * @param targetPeer 发现或手动输入的目标地址和监听端口。
     * @param registrationRoute 沿用本轮确认设备身份的完整路径，包括 VPN 回环代理。
     * @return 注册成功返回对端信息；连接失败、非成功状态或响应不符合协议时返回领域错误。
     */
    suspend fun registerPeerWithDeviceInfo(
        targetPeer: Peer,
        registrationRoute: LocalSendHttpRoute,
    ): Result<Peer, TransferError> = catchingResult(mapError = ::createConnectionError) {

        val registrationRequest = HttpRequestBuilder()
            .apply {

                url(
                    url = protocolCodec.createPeerRouteUrl(
                        targetPeer = targetPeer,
                        routeName = "register",
                    ),
                )
                method = HttpMethod.Post
                timeout {

                    connectTimeoutMillis = 2_000L
                    socketTimeoutMillis = 3_000L
                    requestTimeoutMillis = 5_000L

                }
                setBody(
                    body = TextContent(
                        text = protocolCodec
                            .createLocalDeviceInfo()
                            .toString(),
                        contentType = localSendJsonContentType,
                    ),
                )

            }
        executePeerRequest(
            httpRoute = registrationRoute,
            httpRequest = registrationRequest,
        ) { response ->

            decodePeerResponse(
                response = response,
                targetPeer = targetPeer,
                isProxyProbe = registrationRoute.openProxyConnection != null,
            )

        }
            .flatten()

    }
        .flatten()

    // 普通请求与独占清理请求
    /**
     * 在 Ktor 请求作用域内读取响应，所有平台失败统一返回原始或新建的领域错误。
     *
     * @param ResponseValue 响应回调的结果类型，不限制其是否为另一个领域 Result。
     * @param httpRoute 批次建立时固定的系统、直连或 VPN 本地代理路径。
     * @param httpRequest 已配置 URL、方法和正文的请求，正文可在执行时流式消费。
     * @param readResponse 响应有效期间执行的挂起回调，应在返回前读完所需正文，不向外转移响应流所有权。
     * @return Ok 携带回调结果；客户端关闭、网络请求或回调失败时为 Err，正文领域错误保持原对象。
     */
    suspend fun <ResponseValue> executePeerRequest(
        httpRoute: LocalSendHttpRoute,
        httpRequest: HttpRequestBuilder,
        readResponse: suspend (HttpResponse) -> ResponseValue,
    ): Result<ResponseValue, TransferError> = catchingResult(mapError = ::createPeerRequestError) {

        httpRequest.applyHttpRoute(httpRoute = httpRoute)
        requireSharedHttpClient(wifiRoute = httpRoute.wifiRoute)
            .execute(
                httpRequest = httpRequest,
                readResponse = readResponse,
            )

    }

    /**
     * 用本次清理独占的临时客户端撤销远端会话，不依赖共享客户端。
     *
     * 无论请求如何结束都会关闭临时客户端；请求失败时把关闭失败附加到原原因，
     * 请求成功但关闭失败时返回关闭错误，保证停止后的清理也有明确资源所有权。
     *
     * @param ResponseValue 清理响应回调的结果类型，成功值仅在临时客户端成功关闭后交给调用方。
     * @param httpRoute 批次建立时固定的系统、直连或 VPN 本地代理路径。
     * @param httpRequest 已构造好的远端清理请求，由临时客户端单次执行。
     * @param readResponse 在请求作用域内检查并消费响应；异常会转为领域错误，之后仍尝试关闭客户端。
     * @return 请求和关闭均成功时为 Ok；请求失败为 Err 并附加关闭失败，只有关闭失败时返回该关闭 Err。
     */
    suspend fun <ResponseValue> executePeerCleanupRequest(
        httpRoute: LocalSendHttpRoute,
        httpRequest: HttpRequestBuilder,
        readResponse: suspend (HttpResponse) -> ResponseValue,
    ): Result<ResponseValue, TransferError> = catchingResult(mapError = ::createPeerRequestError) {

        httpRequest.applyHttpRoute(httpRoute = httpRoute)
        KtorLocalSendClient(wifiRoute = httpRoute.wifiRoute)
            .use { temporaryHttpClient ->

                temporaryHttpClient.execute(
                    httpRequest = httpRequest,
                    readResponse = readResponse,
                )

            }

    }

    /** 仅当前请求携带代理连接工厂，上传与独立撤销都必须复核 Wi-Fi 代次。 */
    private fun HttpRequestBuilder.applyHttpRoute(
        httpRoute: LocalSendHttpRoute,
    ) {

        val proxyConnection = httpRoute.openProxyConnection ?: return
        check(httpRoute.wifiRoute != null && httpRoute.wifiRoute === wifiRoute) {

            "Wi-Fi 网络已变化，请重新选择设备"

        }
        attributes.put(vpnProxyConnectionKey, proxyConnection)

    }

    // 有界协议响应读取
    /**
     * 流式读取协议 JSON，限制设备信息和传输协商占用的内存。
     *
     * @param httpResponse 正文尚未消费的协议响应。
     * @param maximumBytes 声明长度和实际读取量的上限，默认允许最多 1 MiB 的协商数据。
     * @return 按 UTF-8 解码的 JSON 对象；超限、读取和解析失败由调用入口包装为领域 Err。
     */
    suspend fun readResponseJson(
        httpResponse: HttpResponse,
        maximumBytes: Int = LOCAL_SEND_METADATA_MAX_BYTES,
    ): JSONObject {

        val declaredLength = httpResponse.headers[HttpHeaders.ContentLength]
            ?.toLongOrNull()
        if (declaredLength != null && declaredLength > maximumBytes) throw IOException("设备返回的元数据过大")
        val responseBuffer = ByteArrayOutputStream()
        val responseChannel = httpResponse.bodyAsChannel()
        val readBuffer = ByteArray(size = 8192)
        while (true) {

            val readBytes = responseChannel.readAvailable(buffer = readBuffer)
            if (readBytes < 0) break
            if (readBytes == 0) continue
            if (responseBuffer.size() + readBytes > maximumBytes) throw IOException("设备返回的元数据过大")
            responseBuffer.write(
                readBuffer,
                0,
                readBytes,
            )

        }
        return JSONObject(responseBuffer.toString("UTF-8"))

    }

    // 共享客户端生命周期
    /**
     * 网络回调可以为同一网卡重建等值快照。代理的请求校验使用引用身份，因此发现和发送必须
     * 共用客户端实际持有的对象，避免代理延迟就绪时将有效的 Wi-Fi 误判为已断开。
     *
     * @param network 最新发现网络。为空时释放旧的直连客户端。
     * @return 使用当前客户端链路身份的快照，系统路径保留原网段且不绑定客户端。
     */
    fun updateDiscoveryNetwork(
        network: LocalSendDiscoveryNetwork?,
    ): LocalSendDiscoveryNetwork? {

        updateWifiRoute(nextRoute = network?.boundWifiRoute)
        if (network == null || network.useSystemRoute) return network
        return network.copy(wifiRoute = wifiRoute)

    }

    /** 由网络引擎在生命周期锁内调用，同一轮监听只分配一个 HTTP 客户端。 */
    fun openPeerConnections() {

        if (sharedHttpClient == null) sharedHttpClient = KtorLocalSendClient()

    }

    /**
     * 由发现会话在生命周期锁中串行更换直连链路，旧网络的请求随旧客户端一起取消。
     *
     * @param nextRoute 候选 Wi-Fi 链路，直连受限时仅供代理判断网段，断开后为 null。
     */
    fun updateWifiRoute(
        nextRoute: LocalSendWifiRoute?,
    ) {

        if (nextRoute == wifiRoute) return
        val previousClient = wifiHttpClient
        wifiHttpClient = nextRoute?.let { route ->

            KtorLocalSendClient(wifiRoute = route)

        }
        previousClient?.close()

    }

    /**
     * 在引擎生命周期锁内停止接入新请求，再取消在途请求并释放共享客户端。
     *
     * @return 客户端已关闭或未启动时为 Ok，平台释放失败时返回保留原始原因的领域错误。
     */
    fun closePeerConnections(): Result<Unit, TransferError> {

        val clientToClose = sharedHttpClient ?: return Ok(value = Unit)
        sharedHttpClient = null
        return catchingResult(
            mapError = { cause ->

                TransferError(
                    message = "无法关闭局域网连接",
                    cause = cause,
                )

            },
        ) {

            try {

                updateWifiRoute(nextRoute = null)

            } finally {

                clientToClose.close()

            }

        }

    }

    /**
     * 读取当前监听周期的客户端，不允许迟到的发送任务重新开启连接。
     *
     * @param wifiRoute 发送或注册开始时选定的网络，旧网络消失后不跨网络重试。
     * @return 正在使用的 HTTP 客户端。引擎关闭时由请求入口将异常转换为传输错误。
     */
    private fun requireSharedHttpClient(
        wifiRoute: LocalSendWifiRoute?,
    ): KtorLocalSendClient {

        val defaultClient = checkNotNull(value = sharedHttpClient) { "局域网连接已关闭" }
        if (wifiRoute == null) return defaultClient
        val directClient = wifiHttpClient
        check(directClient != null && directClient.wifiRoute === wifiRoute) { "Wi-Fi 网络已变化，请重新选择设备" }
        return directClient

    }

    // 请求失败映射
    /**
     * 请求体适配错误保留原领域对象，其余平台请求失败保留原始原因并统一包装。
     *
     * @param failureCause 网络或响应回调失败的原始原因，正文适配异常携带已有领域错误。
     * @return 正文适配错误内的原对象，或保留原始 cause 和可用消息的新 TransferError。
     */
    private fun createPeerRequestError(
        failureCause: Throwable
    ): TransferError =
        (failureCause as? TransferBodyIOException)?.transferError ?: TransferError(
            message = describeConnectionFailure(cause = failureCause),
            cause = failureCause,
        )

    /**
     * 区分普通连接失败与系统拒绝指定网络。只提供排查方向，不将超时一律归因于 VPN。
     *
     * @param cause 平台请求失败的原始原因，仅在领域错误中保留诊断细节。
     * @return 展示给手动连接或主动发送用户的提示。
     */
    private fun describeConnectionFailure(
        cause: Throwable,
    ): String = when {

        wifiRoute != null && (cause is SocketException || cause is SecurityException) -> {

            "无法通过 Wi-Fi 直连。请确认对方在线，且 VPN 和系统允许访问局域网。"

        }
        cause is ConnectException -> {

            "无法连接对方设备。请检查设备地址、端口和 VPN 的局域网访问设置。"

        }
        else -> {

            cause.message ?: "局域网请求失败"

        }

    }

    /**
     * 为设备注册保留统一的用户提示及原始失败原因。
     *
     * @param error 设备注册的原始失败，用于构造连接提示并保留 cause。
     * @return 以“连接失败”开头的领域错误，无可用消息时提示检查局域网和对端应用。
     */
    private fun createConnectionError(
        error: Throwable
    ): TransferError = TransferError(
        message = "连接失败：${describeConnectionFailure(cause = error)}",
        cause = error,
    )

}
