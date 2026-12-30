package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.X509KeyManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

/**
 * 加载或生成本机持久证书；证书保存在不参与 Android 备份的目录，避免克隆设备共用身份。
 *
 * @param context 使用 noBackupFilesDir 持久保存本机 PKCS12 身份，防止系统备份还原后多台设备共用指纹。
 */
internal class LocalIdentity(
    context: Context,
) {

    // 密钥库访问
    /** 每次返回密码副本，防止 Netty 清零临时密码时破坏后续证书访问。 */
    val keyStorePassword: CharArray
        get() = "NativeSend-local-identity".toCharArray()
    val keyStore = KeyStore.getInstance("PKCS12")
    // 证书标识与客户端握手身份
    val certificate: X509Certificate
    val fingerprint: String
    val keyManagers: Array<javax.net.ssl.KeyManager>

    // 身份初始化
    init {

        val identityKeyStoreFile =
            File(
                context.noBackupFilesDir,
                "localsend-identity.p12",
            )
        loadOrCreateIdentityKeyStore(identityKeyStoreFile = identityKeyStoreFile)
        certificate = keyStore.getCertificate("localsend") as X509Certificate
        fingerprint = certificateFingerprint(certificate = certificate)
        keyManagers = createClientIdentityKeyManagers()

    }

    // 本机身份加载、生成与持久化
    /**
     * 读取既有 PKCS12 身份；首次启动时生成证书并持久保存，使后续启动保持相同指纹。
     *
     * @param identityKeyStoreFile 本机不参与备份的 PKCS12 文件；存在则加载，首次使用时生成密钥证书并持久化，随后启动保持相同身份。
     */
    private fun loadOrCreateIdentityKeyStore(
        identityKeyStoreFile: File
    ) {

        if (identityKeyStoreFile.isFile) {

            identityKeyStoreFile
                .inputStream()
                .use { identityInputStream ->

                    keyStore.load(
                        identityInputStream,
                        keyStorePassword,
                    )

                }
            return

        }
        keyStore.load(
            null,
            keyStorePassword,
        )
        generateIdentityCertificate()
        persistIdentityKeyStore(identityKeyStoreFile = identityKeyStoreFile)

    }

    /** 生成 RSA 2048 位密钥和自签证书，并使用系统默认 JCA Provider 写入本机身份仓库。 */
    private fun generateIdentityCertificate() {

        val identityKeyPair = KeyPairGenerator
            .getInstance("RSA")
            .apply {

                initialize(2048)

            }
            .generateKeyPair()
        val certificateSubject = X500Name("CN=NativeSend")
        val certificateCreationTimestamp = System.currentTimeMillis()
        val certificateBuilder =
            JcaX509v3CertificateBuilder(
                certificateSubject,
                BigInteger(
                    128,
                    SecureRandom(),
                ),
                Date(certificateCreationTimestamp - 86_400_000L),
                Date(certificateCreationTimestamp + 10L * 365 * 86_400_000L),
                certificateSubject,
                identityKeyPair.public,
            )
        // 使用系统默认 JCA Provider 处理签名和证书解析。
        val certificateSigner = JcaContentSignerBuilder("SHA256withRSA")
            .build(identityKeyPair.private)
        val generatedCertificate = JcaX509CertificateConverter()
            .getCertificate(certificateBuilder.build(certificateSigner))
        keyStore.setKeyEntry(
            "localsend",
            identityKeyPair.private,
            keyStorePassword,
            arrayOf(generatedCertificate),
        )

    }

    /**
     * 先写入临时 PKCS12 文件再重命名，避免持久身份只写入部分内容。
     *
     * @param identityKeyStoreFile 最终身份文件路径，在同目录先写 .tmp 再重命名，避免写入中断破坏既有身份。
     */
    private fun persistIdentityKeyStore(
        identityKeyStoreFile: File
    ) {

        val temporaryKeyStoreFile =
            File(
                identityKeyStoreFile.parentFile,
                "${identityKeyStoreFile.name}.tmp",
            )
        temporaryKeyStoreFile
            .outputStream()
            .use {

                keyStore.store(
                    it,
                    keyStorePassword,
                )

            }
        check(temporaryKeyStoreFile.renameTo(identityKeyStoreFile)) {

            "无法保存设备证书"

        }

    }

    // 客户端证书选择适配
    /**
     * 为平台证书选择器安装 LocalSend 适配层，仅客户端选择忽略对端的 CA 颁发者提示。
     *
     * @return 绑定本机密钥库的 KeyManager 数组；X509 管理器被包装为 LocalSend 适配器，只放宽客户端证书的颁发者提示筛选。
     */
    private fun createClientIdentityKeyManagers(): Array<javax.net.ssl.KeyManager> {

        val keyManagerFactory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keyManagerFactory.init(
            keyStore,
            keyStorePassword,
        )
        return keyManagerFactory.keyManagers
            .map { keyManager ->

                if (keyManager is X509KeyManager) {

                    LocalSendClientKeyManager(platformKeyManager = keyManager)

                } else {

                    keyManager

                }

            }
            .toTypedArray()

    }

}

/**
 * 计算证书编码的 SHA-256 十六进制指纹，供设备发现和 TLS 身份校验共同使用。
 *
 * @param certificate 要识别的实际证书，摘要覆盖其 DER 编码而非展示名称。
 * @return SHA-256 小写十六进制字符串，不含冒号，供跨平台设备发现和 TLS 身份比较使用。
 */
fun certificateFingerprint(
    certificate: java.security.cert.Certificate
): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(certificate.encoded)
        .joinToString("") {

            "%02x".format(it)

        }

/**
 * 去除指纹中的冒号并统一小写，保证不同平台展示格式可按同一规则比较。
 *
 * @param value 对端或本机指纹文本，可能含冒号或大小写差异，不在此处验证长度和字符是否合法。
 * @return 去掉所有冒号并转小写的比较值，其他字符保持不变。
 */
fun normalizedFingerprint(
    value: String
): String =
    value
        .replace(
            ":",
            "",
        )
        .lowercase()
