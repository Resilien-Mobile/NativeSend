package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.fold
import com.github.michaelbull.result.map
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.orElse
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 管理按设备和证书指纹隔离的 HTTP 客户端，负责注册与有界响应读取。
 *
 * @param protocolCodec 生成注册路由、本机身份并解码对端返回的信息。
 * @param loadLocalIdentity 在创建客户端前取得本机证书和私钥，加载在缓存锁外完成。
 */
internal class LocalSendHttpTransport(
    private val protocolCodec: LocalSendProtocolCodec,
    private val loadLocalIdentity: () -> LocalIdentity,
) {

    // 按设备地址及证书身份隔离的连接缓存
    private val peerHttpClientCacheLock = Any()
    private val peerHttpClients = mutableMapOf<String, KtorLocalSendClient>()
    private var isPeerConnectionCacheOpen = true

    // 手动地址解析与设备注册
    /**
     * 解析手动输入地址并注册设备；未指定协议时保留已有 HTTPS 后备 HTTP 行为。
     *
     * @param deviceAddress 用户输入的主机、IP 或带 http/https 的设备地址；禁止路径和用户凭据，未指定常用端口时使用 LocalSend 默认端口。
     * @return 注册成功时 Ok 携带设备信息；无显式协议时 HTTPS 失败再尝试 HTTP，地址不合法或最终连接失败时为 Err。
     */
    suspend fun registerPeerByAddress(
        deviceAddress: String
    ): Result<Peer, TransferError> = catchingResult(
        mapError = { error ->

            createConnectionError(error = error)

        },
    ) {

        withContext(context = Dispatchers.IO) {

            val trimmedAddress = deviceAddress.trim()
            require(trimmedAddress.isNotBlank()) {

                "请输入设备 IP 地址"

            }
            val hasExplicitProtocol = trimmedAddress.contains(other = "://")
            val parsedAddress = URLBuilder(
                urlString = if (hasExplicitProtocol) trimmedAddress else "https://$trimmedAddress",
            )
                .build()
            require(
                parsedAddress.protocol.name in setOf(
                    "http",
                    "https",
                ) &&
                    parsedAddress.encodedPath in setOf(
                        "",
                        "/",
                    ) && parsedAddress.user.isNullOrEmpty() &&
                    parsedAddress.password.isNullOrEmpty() && parsedAddress.host.isNotBlank(),
            ) {

                "请输入设备地址，而非文件链接"

            }
            val peerPort = if (parsedAddress.port == 443 || parsedAddress.port == 80) {

                LOCAL_SEND_DISCOVERY_PORT

            } else {

                parsedAddress.port

            }
            val targetPeer = Peer(
                fingerprint = "",
                alias = trimmedAddress,
                ip = parsedAddress.host,
                port = peerPort,
                protocol = parsedAddress.protocol.name,
            )
            val registrationResult = registerPeerWithDeviceInfo(targetPeer = targetPeer)
            if (hasExplicitProtocol) {

                registrationResult

            } else {

                registrationResult.orElse {

                    registerPeerWithDeviceInfo(targetPeer = targetPeer.copy(protocol = "http"))

                }

            }

        }

    }
        .flatten()

    /**
     * 交换设备信息，并用实际 TLS 叶证书指纹替换 HTTPS 响应中声明的指纹。
     *
     * @param targetPeer 目标地址、端口、协议和已知指纹；无指纹时允许发现握手，并采用实际 TLS 证书指纹作为结果身份。
     * @return Ok 携带对端注册信息，HTTPS 时其指纹由真实证书覆盖；连接、状态码、身份校验或解码失败为 Err。
     */
    suspend fun registerPeerWithDeviceInfo(
        targetPeer: Peer
    ): Result<Peer, TransferError> = catchingResult(
        mapError = { error ->

            createConnectionError(error = error)

        },
    ) {

        val localSendHttpClient = obtainPeerHttpClient(
            targetPeer = targetPeer,
            isDiscoveryRequest = targetPeer.fingerprint.isBlank(),
        )
        val registrationRequest = HttpRequestBuilder()
            .apply {

                url(
                    url = protocolCodec.createPeerRouteUrl(
                        targetPeer = targetPeer,
                        routeName = "register",
                    ),
                )
                method = HttpMethod.Post
                setBody(
                    body = TextContent(
                        text = protocolCodec
                            .createLocalDeviceInfo()
                            .toString(),
                        contentType = localSendJsonContentType,
                    ),
                )

            }
        executeRequestWithClient(
            peerHttpClient = localSendHttpClient,
            httpRequest = registrationRequest,
        ) { httpResponse ->

            check(httpResponse.status.value in 200..299) {

                "设备返回 ${httpResponse.status.value}"

            }
            val discoveredPeer = protocolCodec.decodePeerInfo(
                deviceInfo = readResponseJson(httpResponse = httpResponse),
                remoteIpAddress = targetPeer.ip,
                defaultPort = targetPeer.port,
                defaultProtocol = targetPeer.protocol,
            )
            localSendHttpClient.peerCertificateFingerprint?.let { actualFingerprint ->

                discoveredPeer.copy(fingerprint = actualFingerprint)

            } ?: discoveredPeer

        }

    }

    // 普通请求与独占清理请求
    /**
     * 在 Ktor 请求作用域内读取响应，所有平台失败统一返回原始或新建的领域错误。
     *
     * @param ResponseValue 响应回调的结果类型，不限制其是否为另一个领域 Result。
     * @param targetPeer 提供连接缓存键及预期证书指纹的设备，普通 HTTPS 请求需通过身份校验。
     * @param httpRequest 已配置 URL、方法和正文的请求，正文可在执行时流式消费。
     * @param readResponse 响应有效期间执行的挂起回调，应在返回前读完所需正文，不向外转移响应流所有权。
     * @return Ok 携带回调结果；客户端创建、网络请求或回调失败时为 Err，正文领域错误保持原对象。
     */
    suspend fun <ResponseValue> executePeerRequest(
        targetPeer: Peer,
        httpRequest: HttpRequestBuilder,
        readResponse: suspend (HttpResponse) -> ResponseValue,
    ): Result<ResponseValue, TransferError> = catchingResult(
        mapError = { error ->

            createPeerRequestError(failureCause = error)

        },
    ) {

        executeRequestWithClient(
            peerHttpClient = obtainPeerHttpClient(targetPeer = targetPeer),
            httpRequest = httpRequest,
            readResponse = readResponse,
        )

    }

    /**
     * 用本次清理独占的临时客户端撤销远端会话，不读取或写入普通请求缓存。
     *
     * 无论请求如何结束都会关闭临时客户端；请求失败时把关闭失败附加到原原因，
     * 请求成功但关闭失败时返回关闭错误，保证停止后的清理也有明确资源所有权。
     *
     * @param ResponseValue 清理响应回调的结果类型，成功值仅在临时客户端成功关闭后交给调用方。
     * @param targetPeer 要撤销会话的设备身份，用于创建独占临时客户端，不写入普通连接缓存。
     * @param httpRequest 已构造好的远端清理请求，由临时客户端单次执行。
     * @param readResponse 在请求作用域内检查并消费响应；异常会转为领域错误，之后仍尝试关闭客户端。
     * @return 请求和关闭均成功时为 Ok；请求失败为 Err 并附加关闭失败，只有关闭失败时返回该关闭 Err。
     */
    suspend fun <ResponseValue> executePeerCleanupRequest(
        targetPeer: Peer,
        httpRequest: HttpRequestBuilder,
        readResponse: suspend (HttpResponse) -> ResponseValue,
    ): Result<ResponseValue, TransferError> {

        var cleanupHttpClient: KtorLocalSendClient? = null
        val requestResult = catchingResult(
            mapError = { error ->

                createPeerRequestError(failureCause = error)

            },
        ) {

            val temporaryHttpClient = KtorLocalSendClient(
                identity = loadLocalIdentity(),
                peer = targetPeer,
            )
            cleanupHttpClient = temporaryHttpClient
            executeRequestWithClient(
                peerHttpClient = temporaryHttpClient,
                httpRequest = httpRequest,
                readResponse = readResponse,
            )

        }
        val closeResult = cleanupHttpClient?.close() ?: Ok(value = Unit)
        return requestResult.fold(
            success = { responseValue ->

                closeResult.map {

                    responseValue

                }

            },
            failure = { requestError ->

                var requestErrorWithCleanup = requestError
                closeResult.onErr { closeError ->

                    val requestFailureCause = requestError.cause ?: IOException(requestError.message)
                    val closeFailureCause = closeError.cause ?: IOException(closeError.message)
                    if (requestFailureCause !== closeFailureCause) requestFailureCause.addSuppressed(closeFailureCause)
                    requestErrorWithCleanup = requestError.copy(cause = requestFailureCause)

                }
                Err(error = requestErrorWithCleanup)

            },
        )

    }

    // 有界协议响应读取
    /**
     * 以流式方式读取最多 1 MiB 的协议 JSON，避免远端元数据耗尽内存。
     *
     * @param httpResponse 正文尚未消费的协议响应；声明长度和实际累计读取均不得超过 1 MiB。
     * @return 按 UTF-8 解码的 JSON 对象；超限、读取和解析失败由调用入口包装为领域 Err。
     */
    suspend fun readResponseJson(
        httpResponse: HttpResponse
    ): JSONObject {

        val declaredLength = httpResponse.headers[HttpHeaders.ContentLength]
            ?.toLongOrNull()
        if (declaredLength != null && declaredLength > LOCAL_SEND_METADATA_MAX_BYTES) throw IOException("设备返回的元数据过大")
        val responseBuffer = ByteArrayOutputStream()
        val responseChannel = httpResponse.bodyAsChannel()
        val readBuffer = ByteArray(size = 8192)
        while (true) {

            val readBytes = responseChannel.readAvailable(buffer = readBuffer)
            if (readBytes < 0) break
            if (readBytes == 0) continue
            if (responseBuffer.size() + readBytes > LOCAL_SEND_METADATA_MAX_BYTES) throw IOException("设备返回的元数据过大")
            responseBuffer.write(
                readBuffer,
                0,
                readBytes,
            )

        }
        return JSONObject(responseBuffer.toString("UTF-8"))

    }

    // 连接缓存生命周期
    /** 在引擎启动网络服务时重新开放普通请求缓存，所有入口状态都由缓存锁保护。 */
    fun openPeerConnections() {

        synchronized(peerHttpClientCacheLock) {

            isPeerConnectionCacheOpen = true

        }

    }

    /**
     * 先在缓存锁内关闭新建入口，再关闭并移除现有连接；其余关闭失败附加到首个原因。
     *
     * @return 所有缓存连接均关闭时为 Ok；关闭入口后仍尝试释放全部客户端，失败时为 Err 并保留首个原因及附加原因。
     */
    fun closePeerConnections(): Result<Unit, TransferError> = catchingResult(
        mapError = { error ->

            TransferError(
                message = "无法关闭局域网连接",
                cause = error,
            )

        },
    ) {

        synchronized(peerHttpClientCacheLock) {

            isPeerConnectionCacheOpen = false
            var firstFailure: TransferError? = null
            peerHttpClients.values.forEach { peerHttpClient ->

                peerHttpClient
                    .close()
                    .onErr { transferError ->

                        if (firstFailure == null) {

                            firstFailure = transferError

                        } else {

                            val firstFailureCause = firstFailure?.cause
                            val additionalFailureCause = transferError.cause
                            if (firstFailureCause != null && additionalFailureCause != null && firstFailureCause !== additionalFailureCause) {

                                firstFailureCause.addSuppressed(additionalFailureCause)

                            }

                        }

                    }

            }
            peerHttpClients.clear()
            firstFailure?.let {

                Err(error = it)

            } ?: Ok(value = Unit)

        }

    }
        .flatten()

    // 客户端取得与单次请求适配
    /**
     * 在同一缓存锁内检查开放状态并创建客户端，停止后拒绝重建，证书加载保留在锁外。
     *
     * @param targetPeer 目标协议、IP、端口和指纹，组合为客户端缓存键，确保不同身份不共用连接。
     * @param isDiscoveryRequest true 时不预设对端指纹，用握手结果建立发现身份；false 使用设备已知指纹校验。
     * @return 缓存中的客户端或新建并缓存的客户端；缓存已关闭时拒绝创建，异常由上层请求入口包装。
     */
    private fun obtainPeerHttpClient(
        targetPeer: Peer,
        isDiscoveryRequest: Boolean = false,
    ): KtorLocalSendClient {

        val localIdentity = loadLocalIdentity()
        val expectedPeerCertificateFingerprint = if (isDiscoveryRequest) {

            ""

        } else {

            normalizedFingerprint(value = targetPeer.fingerprint)

        }
        return synchronized(peerHttpClientCacheLock) {

            check(isPeerConnectionCacheOpen) {

                "局域网连接已关闭"

            }
            val peerConnectionKey = "${targetPeer.protocol}:${targetPeer.ip}:${targetPeer.port}:$expectedPeerCertificateFingerprint"
            peerHttpClients.getOrPut(key = peerConnectionKey) {

                KtorLocalSendClient(
                    identity = localIdentity,
                    peer = targetPeer,
                    discovery = isDiscoveryRequest,
                )

            }

        }

    }

    /**
     * 在调用方指定的客户端请求作用域内读取响应，让缓存请求和一次性清理共享协议行为。
     *
     * @param ResponseValue 回调完成响应消费后产生的值类型。
     * @param peerHttpClient 执行请求的已创建客户端，生命周期由缓存或清理入口管理，本方法不关闭它。
     * @param httpRequest 已配置好的请求构建器，通过 Ktor prepareRequest 创建单次请求。
     * @param readResponse 在 Ktor execute 作用域内读取状态或正文，作用域退出后不再持有响应资源。
     * @return 回调结果原样返回；执行或回调异常由外层 Result 边界捕获。
     */
    private suspend fun <ResponseValue> executeRequestWithClient(
        peerHttpClient: KtorLocalSendClient,
        httpRequest: HttpRequestBuilder,
        readResponse: suspend (HttpResponse) -> ResponseValue,
    ): ResponseValue = peerHttpClient.httpClient
        .prepareRequest(builder = httpRequest)
        .execute { httpResponse ->

            readResponse(httpResponse)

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
            message = failureCause.message ?: "局域网请求失败",
            cause = failureCause,
        )

    /**
     * 为手动连接和设备注册保留统一的用户提示及原始失败原因。
     *
     * @param error 手动地址解析或设备注册的原始失败，用于构造连接提示并保留 cause。
     * @return 以“连接失败”开头的领域错误，无可用消息时提示检查局域网和对端应用。
     */
    private fun createConnectionError(
        error: Throwable
    ): TransferError = TransferError(
        message = "连接失败：${error.message ?: "请确认两台设备在同一局域网且 LocalSend 已打开"}",
        cause = error,
    )

}
