package com.baidaidai.nativesend.data.transfer.network

import com.github.michaelbull.result.getOrElse
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/**
 * 将 LocalSend 证书指纹校验接入 JSSE 握手，兼容设备自签证书。
 *
 * @param peerCertificateVerifier 对实际叶证书执行发现或已知指纹匹配，成功时记录本次对端身份。
 */
internal class LocalSendPeerTrustManager(
    private val peerCertificateVerifier: LocalSendPeerCertificateVerifier,
) : X509TrustManager {

    // JSSE 颁发者提示与指纹信任适配
    /**
     * 返回空 CA 颁发者列表；设备身份由实际叶证书指纹确定。
     *
     * @return 空颁发者数组；LocalSend 自签设备的信任依据为实际叶证书指纹，未宣称信任任何系统 CA。
     */
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    /**
     * 按相同的指纹规则校验客户端证书，供平台要求双向证书检查时使用。
     *
     * @param chain TLS 客户端提供的证书链，以第一项叶证书验证；null 或空数组将导致握手拒绝。
     * @param authType 平台提供的认证类型提示，透传到共享检查入口，身份判定仍由叶证书指纹完成。
     */
    override fun checkClientTrusted(
        chain: Array<out X509Certificate>?,
        authType: String?,
    ) {

        checkServerTrusted(
            chain = chain,
            authType = authType,
        )

    }

    /**
     * 检查对端叶证书；失败仅在 JCA 契约边界转换为 CertificateException 以拒绝握手。
     *
     * @param chain TLS 服务端提供的证书链，仅取真实叶证书进行指纹检查，缺失时验证失败。
     * @param authType 平台认证类型提示，本实现不按该字段另设信任规则；验证失败仅在 JSSE 契约边界适配为握手拒绝。
     */
    override fun checkServerTrusted(
        chain: Array<out X509Certificate>?,
        authType: String?,
    ) {

        peerCertificateVerifier
            .verifyPeerCertificate(certificate = chain?.firstOrNull())
            .getOrElse { failure ->

                throw CertificateException(
                    failure.message,
                    failure.cause,
                )

            }

    }

}
