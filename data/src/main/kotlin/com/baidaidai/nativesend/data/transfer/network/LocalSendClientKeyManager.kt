package com.baidaidai.nativesend.data.transfer.network

import java.net.Socket
import java.security.Principal
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509KeyManager

/**
 * 为 LocalSend 选择本机客户端证书，兼容对端发送的自签证书颁发者提示。
 *
 * @param platformKeyManager 由本机密钥库创建的平台管理器，实际私钥与证书链仍由它提供，不复制私钥。
 */
internal class LocalSendClientKeyManager(
    private val platformKeyManager: X509KeyManager,
) : X509ExtendedKeyManager() {

    // 客户端证书选择与自签身份兼容
    /**
     * 按密钥类型列出本机客户端证书，忽略不适用于 LocalSend 自签身份的 CA 颁发者提示。
     *
     * @param keyType 握手要求的密钥类型，继续交给平台筛选可用客户端证书。
     * @param issuers 对端接受的 CA 提示，此客户端入口有意忽略，以兼容 LocalSend 自签身份。
     * @return 平台找到的客户端别名数组；无适用证书时为 null。
     */
    override fun getClientAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = platformKeyManager.getClientAliases(
        keyType,
        null,
    )

    /**
     * 为套接字握手选择本机客户端证书；保留密钥类型筛选并忽略对端 CA 提示。
     *
     * @param keyType 对端可接受的客户端密钥类型列表，顺序和内容原样交给平台。
     * @param issuers 对端 CA 提示，客户端身份为自签证书，因此选择时传 null 忽略此限制。
     * @param socket 当前握手套接字，保留给平台作连接相关的证书选择，可为 null。
     * @return 可用于本次客户端握手的别名；平台没有适用项时为 null。
     */
    override fun chooseClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = platformKeyManager.chooseClientAlias(
        keyType,
        null,
        socket,
    )

    /**
     * 为 SSLEngine 选择客户端证书；旧式 KeyManager 则回退到套接字选择接口。
     *
     * @param keyType SSLEngine 请求的客户端密钥类型列表，保留平台类型筛选。
     * @param issuers 对端 CA 提示，此客户端入口忽略以兼容自签证书。
     * @param engine 当前握手引擎；平台支持扩展管理器时传入，否则以无套接字方式回退选择。
     * @return 选中的客户端证书别名；无匹配身份时为 null。
     */
    override fun chooseEngineClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String? = if (platformKeyManager is X509ExtendedKeyManager) {

        platformKeyManager.chooseEngineClientAlias(
            keyType,
            null,
            engine,
        )

    } else {

        platformKeyManager.chooseClientAlias(
            keyType,
            null,
            null,
        )

    }

    // 服务端证书选择透传
    /**
     * 按平台原有规则列出服务端证书，完整保留调用方提供的颁发者筛选。
     *
     * @param keyType 服务端证书所需密钥类型，完全沿用平台筛选。
     * @param issuers 调用方指定的颁发者列表，服务端入口原样保留，不使用客户端放宽规则。
     * @return 平台匹配到的服务端别名；无匹配时为 null。
     */
    override fun getServerAliases(
        keyType: String?,
        issuers: Array<out Principal>?,
    ): Array<String>? = platformKeyManager.getServerAliases(
        keyType,
        issuers,
    )

    /**
     * 将服务端证书选择交给平台 KeyManager，不改变服务端的证书筛选规则。
     *
     * @param keyType 当前服务端握手需要的密钥类型。
     * @param issuers 服务端证书选择的颁发者限制，原样交给平台。
     * @param socket 当前服务端握手连接，可为 null，由平台处理连接上下文。
     * @return 平台选择的服务端别名；无法选择时为 null。
     */
    override fun chooseServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String? = platformKeyManager.chooseServerAlias(
        keyType,
        issuers,
        socket,
    )

    /**
     * 为 SSLEngine 选择服务端证书；平台不支持该入口时回退到套接字接口。
     *
     * @param keyType 当前服务端引擎握手需要的密钥类型。
     * @param issuers 颁发者筛选限制，扩展或回退选择路径均原样保留。
     * @param engine 当前服务端握手引擎，平台不支持扩展接口时回退到无套接字的选择入口。
     * @return 平台选出的服务端别名；没有可用证书时为 null。
     */
    override fun chooseEngineServerAlias(
        keyType: String?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String? = if (platformKeyManager is X509ExtendedKeyManager) {

        platformKeyManager.chooseEngineServerAlias(
            keyType,
            issuers,
            engine,
        )

    } else {

        platformKeyManager.chooseServerAlias(
            keyType,
            issuers,
            null,
        )

    }

    // 证书链与私钥读取
    /**
     * 返回指定别名的完整证书链，供 TLS 握手发送本机证书。
     *
     * @param alias 先前选定的本机证书别名，可为 null，由平台管理器决定是否有匹配项。
     * @return 平台保存的证书链；别名不存在或不适用时为 null。
     */
    override fun getCertificateChain(
        alias: String?
    ): Array<X509Certificate>? = platformKeyManager.getCertificateChain(alias)

    /**
     * 返回指定别名对应的私钥，供平台完成握手签名。
     *
     * @param alias 要完成握手签名的本机身份别名，可为 null，不在适配层重新解析密钥。
     * @return 平台管理的私钥；别名无对应私钥时为 null，所有权仍属于平台密钥管理器。
     */
    override fun getPrivateKey(
        alias: String?
    ): PrivateKey? = platformKeyManager.getPrivateKey(alias)

}

