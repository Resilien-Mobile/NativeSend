package com.baidaidai.nativesend.data.transfer.network

import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * 保留平台套接字实现，将协议版本限制为 TLS 1.2 / 1.3。
 *
 * @param platformSocketFactory 本机 TLS 上下文创建的平台工厂，连接、密码套件与底层 Socket 所有权约定均由它维护。
 */
internal class LocalSendSocketFactory(
    private val platformSocketFactory: SSLSocketFactory,
) : SSLSocketFactory() {

    // 平台密码套件查询
    /**
     * 返回平台默认密码套件，不自行替换平台维护的套件列表。
     *
     * @return 平台默认启用的密码套件数组，适配器不增删套件。
     */
    override fun getDefaultCipherSuites(): Array<String> = platformSocketFactory.defaultCipherSuites

    /**
     * 返回当前平台支持的完整密码套件列表，供 TLS 客户端按需协商。
     *
     * @return 平台支持的完整密码套件数组，仍按平台规则协商。
     */
    override fun getSupportedCipherSuites(): Array<String> = platformSocketFactory.supportedCipherSuites

    /**
     * 创建尚未连接的 TLS 套接字，并限制为平台支持的 TLS 1.2 / 1.3。
     *
     * @return 尚未连接的 Socket；若为 SSLSocket，已将启用协议限制到平台支持的 TLS 1.2 和 1.3，调用方负责关闭。
     */
    override fun createSocket(): Socket = configureTlsProtocols(socket = platformSocketFactory.createSocket())

    /**
     * 在已有连接上建立 TLS 层，保留平台对底层套接字关闭行为的约定。
     *
     * @param socket 已连接的底层 Socket，在其上封装 TLS 层，原始资源所有权受 autoClose 控制。
     * @param host 用于本次 TLS 连接的目标主机名，原样交给平台处理，可为 null。
     * @param port 远端 TLS 服务端口，连接行为由平台工厂完成。
     * @param autoClose true 时关闭返回的 TLS Socket 也关闭底层 Socket，false 时底层连接由调用方继续管理。
     * @return 已封装现有连接且限制启用协议的 TLS Socket，调用方负责按 autoClose 约定关闭。
     */
    override fun createSocket(
        socket: Socket?,
        host: String?,
        port: Int,
        autoClose: Boolean,
    ): Socket = configureTlsProtocols(
        socket = platformSocketFactory.createSocket(
            socket,
            host,
            port,
            autoClose,
        ),
    )

    /**
     * 连接指定主机和端口，并为新建的 TLS 套接字应用协议版本限制。
     *
     * @param host 要解析并连接的远端主机名，可为 null，具体解析规则交给平台。
     * @param port 远端服务监听端口。
     * @return 平台连接后的 Socket，并在 TLS 实现上应用 TLS 1.2/1.3 限制，调用方负责关闭。
     */
    override fun createSocket(
        host: String?,
        port: Int,
    ): Socket = configureTlsProtocols(
        socket = platformSocketFactory.createSocket(
            host,
            port,
        ),
    )

    /**
     * 绑定指定本地地址和端口后连接远端主机，适配平台的双地址套接字入口。
     *
     * @param host 要解析连接的远端主机名，沿用平台解析行为。
     * @param port 远端服务监听端口。
     * @param localHost 连接前绑定的本地网卡地址，可为 null 以使用平台默认地址。
     * @param localPort 连接前绑定的本地端口，0 允许系统分配。
     * @return 从指定本地地址连接远端的 Socket，TLS 启用协议已限制，调用方负责关闭。
     */
    override fun createSocket(
        host: String?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int,
    ): Socket = configureTlsProtocols(
        socket = platformSocketFactory.createSocket(
            host,
            port,
            localHost,
            localPort,
        ),
    )

    /**
     * 通过已解析的远端地址连接并应用协议版本限制，避免重复解析主机名。
     *
     * @param host 已解析的远端地址，无需再次解析域名；可为 null，由平台实现处理。
     * @param port 远端服务监听端口。
     * @return 连接该地址后的 Socket，TLS 实现启用协议已限制，调用方负责关闭。
     */
    override fun createSocket(
        host: InetAddress?,
        port: Int,
    ): Socket = configureTlsProtocols(
        socket = platformSocketFactory.createSocket(
            host,
            port,
        ),
    )

    /**
     * 使用指定的本地与远端地址创建连接，并为 TLS 层应用同一协议限制。
     *
     * @param host 已解析的远端网卡地址，连接规则交给平台。
     * @param port 远端服务监听端口。
     * @param localHost 连接前绑定的本地地址，可为 null 使用平台默认值。
     * @param localPort 连接前绑定的本地端口，0 允许系统分配。
     * @return 已绑定本地地址并连接远端的 Socket，TLS 启用协议已限制，调用方负责关闭。
     */
    override fun createSocket(
        host: InetAddress?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int,
    ): Socket = configureTlsProtocols(
        socket = platformSocketFactory.createSocket(
            host,
            port,
            localHost,
            localPort,
        ),
    )

    // TLS 协议版本限制
    /**
     * 只调整 TLS 套接字的启用协议，保留平台提供的实现和其他连接属性。
     *
     * @param socket 平台刚创建的 Socket，仅在其为 SSLSocket 时修改 enabledProtocols，不改变其他属性或所有权。
     * @return 与输入相同的 Socket 实例，TLS 版本取平台支持列表与 TLS 1.2/1.3 的交集。
     */
    private fun configureTlsProtocols(
        socket: Socket
    ): Socket = socket.apply {

        if (this is SSLSocket) {

            enabledProtocols = supportedProtocols
                .filter { protocol ->

                    protocol == "TLSv1.2" || protocol == "TLSv1.3"

                }
                .toTypedArray()

        }

    }

}
