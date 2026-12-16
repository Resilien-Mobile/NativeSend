package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import java.io.File
import java.math.BigInteger
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509KeyManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

/** A private, stable identity; excluded from Android backup so cloned devices never share it. */
internal class LocalIdentity(
    context: Context,
) {
    private val password = "NativeSend-local-identity".toCharArray()
    private val store = KeyStore.getInstance("PKCS12")
    val certificate: X509Certificate
    val fingerprint: String
    val sslContext: SSLContext
    val keyManagers: Array<javax.net.ssl.KeyManager>

    init {
        val file =
            File(
                context.noBackupFilesDir,
                "localsend-identity.p12",
            )
        if (file.isFile) {
            file.inputStream().use {
                store.load(
                    it,
                    password,
                )
            }
        } else {
            store.load(
                null,
                password,
            )
            val provider = BouncyCastleProvider()
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val subject = X500Name("CN=NativeSend")
            val now = System.currentTimeMillis()
            val builder =
                JcaX509v3CertificateBuilder(
                    subject,
                    BigInteger(
                        128,
                        SecureRandom(),
                    ),
                    Date(now - 86_400_000L),
                    Date(now + 10L * 365 * 86_400_000L),
                    subject,
                    pair.public,
                )
            val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(provider).build(pair.private)
            val cert = JcaX509CertificateConverter().setProvider(provider).getCertificate(builder.build(signer))
            store.setKeyEntry(
                "localsend",
                pair.private,
                password,
                arrayOf(cert),
            )
            val temporary =
                File(
                    file.parentFile,
                    "${file.name}.tmp",
                )
            temporary.outputStream().use {
                store.store(
                    it,
                    password,
                )
            }
            check(temporary.renameTo(file)) { "无法保存设备证书" }
        }
        certificate = store.getCertificate("localsend") as X509Certificate
        fingerprint = certificateFingerprint(certificate = certificate)
        val manager = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        manager.init(
            store,
            password,
        )
        keyManagers = manager.keyManagers.map { keyManager ->
            if (keyManager is X509KeyManager) {
                LocalSendClientKeyManager(delegate = keyManager)
            } else {
                keyManager
            }
        }.toTypedArray()
        sslContext =
            SSLContext.getInstance("TLS").apply {
                init(
                    keyManagers,
                    null,
                    SecureRandom(),
                )
            }
    }
}

/** LocalSend accepts self-signed client identities; its issuer hints are not a CA allowlist. */
private class LocalSendClientKeyManager(
    private val delegate: X509KeyManager,
) : X509ExtendedKeyManager() {
    override fun getClientAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = delegate.getClientAliases(
        keyType,
        null,
    )

    override fun chooseClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = delegate.chooseClientAlias(
        keyType,
        null,
        socket,
    )

    override fun chooseEngineClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String? = if (delegate is X509ExtendedKeyManager) {
        delegate.chooseEngineClientAlias(
            keyType,
            null,
            engine,
        )
    } else {
        delegate.chooseClientAlias(
            keyType,
            null,
            null,
        )
    }

    override fun getServerAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = delegate.getServerAliases(
        keyType,
        issuers,
    )

    override fun chooseServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = delegate.chooseServerAlias(
        keyType,
        issuers,
        socket,
    )

    override fun chooseEngineServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String? = if (delegate is X509ExtendedKeyManager) {
        delegate.chooseEngineServerAlias(
            keyType,
            issuers,
            engine,
        )
    } else {
        delegate.chooseServerAlias(
            keyType,
            issuers,
            null,
        )
    }

    override fun getCertificateChain(alias: String?): Array<X509Certificate>? = delegate.getCertificateChain(alias)

    override fun getPrivateKey(alias: String?): PrivateKey? = delegate.getPrivateKey(alias)
}

fun certificateFingerprint(certificate: java.security.cert.Certificate): String =
    MessageDigest.getInstance("SHA-256").digest(certificate.encoded).joinToString("") { "%02x".format(it) }

fun normalizedFingerprint(value: String): String =
    value
        .replace(
            ":",
            "",
        ).lowercase()
