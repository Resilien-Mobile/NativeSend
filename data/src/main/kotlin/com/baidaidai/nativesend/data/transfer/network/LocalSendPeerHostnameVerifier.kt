package com.baidaidai.nativesend.data.transfer.network

import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLSession

/**
 * 用已发现设备的证书指纹验证局域网连接，而不是要求设备证书包含当前 IP 主机名。
 *
 * @param peerCertificateVerifier 使用发现所得预期指纹核验实际 TLS 叶证书，替代局域网 IP 与证书主机名匹配。
 */
internal class LocalSendPeerHostnameVerifier(
    private val peerCertificateVerifier: LocalSendPeerCertificateVerifier,
) : HostnameVerifier {

    /**
     * 读取真实握手会话进行指纹校验，校验失败拒绝该连接。
     *
     * @param hostname 平台传入的连接主机名，本实现不依赖局域网 IP 是否列于自签证书 SAN。
     * @param session 本次真实 TLS 握手会话，其叶证书必须满足已知或发现阶段的指纹校验。
     * @return 实际会话证书通过指纹验证时为 true；证书缺失、读取失败或不匹配时为 false。
     */
    override fun verify(
        hostname: String,
        session: SSLSession,
    ): Boolean = peerCertificateVerifier.verifyPeerSession(sslSession = session)

}
