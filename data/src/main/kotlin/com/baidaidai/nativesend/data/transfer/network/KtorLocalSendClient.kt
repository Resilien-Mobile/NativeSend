package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Result
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import java.security.SecureRandom
import javax.net.ssl.SSLContext
import kotlinx.coroutines.cancel

/**
 * 使用 Android 的 JSSE 证书选择，兼容 LocalSend 的自签客户端证书。
 *
 * @param identity 本机持久身份，向需要客户端证书的 LocalSend 对端提供证书与握手签名私钥。
 * @param peer 连接目标身份；普通 HTTPS 请求以其已知指纹校验实际叶证书。
 * @param discovery true 用于首次发现，不预设指纹而记录实际证书；false 使用设备的已知指纹，非空时必须匹配。
 */
internal class KtorLocalSendClient(
    identity: LocalIdentity,
    peer: Peer,
    discovery: Boolean = false,
) {

    // 对端身份与握手结果
    private val peerCertificateVerifier = LocalSendPeerCertificateVerifier(
        expectedCertificateFingerprint = if (discovery) "" else normalizedFingerprint(value = peer.fingerprint),
    )
    /** 最近一次通过本地叶证书校验的实际指纹；尚未验证到对端证书时为 null。 */
    val peerCertificateFingerprint: String? get() = peerCertificateVerifier.peerCertificateFingerprint
    private val peerTrustManager = LocalSendPeerTrustManager(peerCertificateVerifier = peerCertificateVerifier)
    private val peerHostnameVerifier = LocalSendPeerHostnameVerifier(peerCertificateVerifier = peerCertificateVerifier)

    // TLS 与 HTTP 资源
    private val peerTlsContext = SSLContext
        .getInstance("TLS")
        .apply {

            init(
                identity.keyManagers,
                arrayOf(peerTrustManager),
                SecureRandom(),
            )

        }
    private val peerSocketFactory = LocalSendSocketFactory(platformSocketFactory = peerTlsContext.socketFactory)

    val httpClient = HttpClient(engineFactory = Android) {

        expectSuccess = false
        followRedirects = false
        install(plugin = HttpTimeout) {

            connectTimeoutMillis = 5_000
            socketTimeoutMillis = 90_000
            requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS

        }
        engine {

            connectTimeout = 5_000
            socketTimeout = 90_000
            sslManager = { connection ->

                connection.sslSocketFactory = peerSocketFactory
                connection.hostnameVerifier = peerHostnameVerifier

            }

        }

    }

    // 客户端资源释放
    /**
     * 取消正在进行的请求并关闭连接；关闭失败保留为领域错误交给引擎上报。
     *
     * @return 请求协程取消且 HttpClient 成功关闭时为 Ok；关闭过程失败为保留 cause 的 Err，由拥有客户端的传输层处理。
     */
    fun close(): Result<Unit, TransferError> =
        catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法关闭局域网连接",
                    cause = error,
                )

            },
        ) {

            httpClient.coroutineContext.cancel()
            httpClient.close()

        }

}
