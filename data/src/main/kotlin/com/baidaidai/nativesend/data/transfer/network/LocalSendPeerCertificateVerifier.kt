package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.fold
import java.security.cert.X509Certificate
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLSession

/**
 * 校验对端实际 TLS 证书；发现阶段记录指纹，已知设备则必须匹配已发现的指纹。
 *
 * @param expectedCertificateFingerprint 已规范化的预期 SHA-256 指纹；空白用于首次发现并记录真实指纹，非空时必须精确匹配。
 */
internal class LocalSendPeerCertificateVerifier(
    private val expectedCertificateFingerprint: String,
) {

    // 仅保存校验成功的真实握手身份
    private val capturedPeerCertificateFingerprint = AtomicReference<String?>(null)
    /** 最近一次验证成功的实际指纹；尚未完成验证时为 null。 */
    val peerCertificateFingerprint: String? get() = capturedPeerCertificateFingerprint.get()

    // 实际证书与握手会话验证
    /**
     * 计算叶证书 SHA-256 并与期望值比较，只有校验成功才更新已捕获的对端指纹。
     *
     * @param certificate 实际握手得到的叶证书；null 表示对端未提供证书，不能建立身份。
     * @return 缺证书、摘要计算或指纹不匹配时为 Err；匹配或发现阶段首次接收时为 Ok 实际指纹，并原子更新已捕获值。
     */
    fun verifyPeerCertificate(
        certificate: X509Certificate?
    ): Result<String, TransferError> {

        if (certificate == null) return Err(error = TransferError(message = "设备没有提供证书"))
        return catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法读取设备证书：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )

            },
        ) {

            certificateFingerprint(certificate = certificate)

        }
            .andThen { actualCertificateFingerprint ->

                if (expectedCertificateFingerprint.isNotBlank() && actualCertificateFingerprint != expectedCertificateFingerprint) {

                    Err(error = TransferError(message = "设备证书与发现时不一致，请重新发现设备"))

                } else {

                    capturedPeerCertificateFingerprint.set(actualCertificateFingerprint)
                    Ok(value = actualCertificateFingerprint)

                }

            }

    }

    /**
     * 从已建立的 TLS 会话再次校验叶证书，将结果适配为平台主机名校验所需的布尔值。
     *
     * @param sslSession 已建立的 TLS 会话，从 peerCertificates 第一项读取真实叶证书，不使用远端声明的身份字段。
     * @return 证书存在且通过同一指纹校验时为 true；获取证书或验证失败时为 false，用于拒绝连接。
     */
    fun verifyPeerSession(
        sslSession: SSLSession
    ): Boolean = catchingResult(
        mapError = { error ->

            TransferError(
                message = "无法读取 TLS 会话证书",
                cause = error,
            )

        },
    ) {

        sslSession.peerCertificates.firstOrNull() as? X509Certificate

    }
        .andThen { certificate ->

            verifyPeerCertificate(certificate = certificate)

        }
        .fold(
            success = {

                true

            },
            failure = {

                false

            },
        )

}
