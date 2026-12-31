package com.baidaidai.nativesend.data.transfer.network

import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.Proxy
import java.net.URL
import java.nio.ByteBuffer

/**
 * 一次 Wi-Fi 连接的局域网范围。普通网络仅用于确定发现范围，显式授权直连后才用于绑定请求。
 *
 * @property network Android 向本应用提供的非 VPN Wi-Fi 网络，丢失后不再用于新请求。
 * @property localAddress 此网络上的 IPv4 地址和实际前缀长度，不假定家用路由器使用 /24。
 * @property isBlocked 系统限制 Wi-Fi 直连时保留网段信息，仅供判断本地代理的适用范围。
 * @property interfaceName 组播收发使用的 Wi-Fi 网卡名称。
 */
internal data class LocalSendWifiRoute(
    val network: Network,
    val localAddress: LinkAddress,
    val interfaceName: String,
    val isBlocked: Boolean = false,
) {

    /**
     * 仅匹配当前链路的标准 IPv4 字面量。主机名、其他网段和回环地址沿用系统路由。
     *
     * @param host 来自发现或手动连接的主机部分，匹配过程不触发 DNS 查询。
     * @param requirePrivateAddress 代理选路额外要求目标属于私有地址范围，避免过宽前缀包含公网地址。
     * @return 地址是否满足本次 Wi-Fi 路由的范围约束。
     */
    fun containsPeer(
        host: String,
        requirePrivateAddress: Boolean = false,
    ): Boolean {

        val octets = host.split('.')
        if (octets.size != 4 || localAddress.prefixLength !in 1..32) return false
        val addressBytes = ByteArray(size = 4) { index ->

            val octet = octets[index].toIntOrNull() ?: return false
            if (octet !in 0..255 || octet.toString() != octets[index]) return false
            octet.toByte()

        }
        val peerAddress = InetAddress.getByAddress(addressBytes)
        if (requirePrivateAddress && !peerAddress.isSiteLocalAddress) return false
        if (peerAddress.isLoopbackAddress || peerAddress.isAnyLocalAddress || peerAddress.isMulticastAddress) return false

        // 只比较网络前缀，避免把 VPN 中可路由的其他私网地址当成本地邻居。
        val differingBits = ByteBuffer.wrap(addressBytes).int xor ByteBuffer.wrap(localAddress.address.address).int
        return differingBits.countLeadingZeroBits() >= localAddress.prefixLength

    }

    /**
     * 返回当前私有 Wi-Fi 子网的候选地址，最多覆盖本机所在的 /24。
     * 更小的子网按实际前缀计算，跳过本机、网络地址和广播地址，不涉及蜂窝网络或 VPN 虚拟地址。
     */
    fun localDiscoveryAddresses(): Sequence<String> {

        val address = localAddress.address
        if (!address.isSiteLocalAddress || address !is Inet4Address) return emptySequence()
        val prefixLength = localAddress.prefixLength
        if (prefixLength !in 1..30) return emptySequence()

        val localOctets = address.address
        val localHost = localOctets.last().toInt() and 0xff
        val hostMask = (1 shl (32 - prefixLength.coerceAtLeast(minimumValue = 24))) - 1
        val network = localHost and hostMask.inv()
        val broadcast = network or hostMask
        val subnet = address.hostAddress?.substringBeforeLast(delimiter = '.') ?: return emptySequence()
        return (network + 1 until broadcast)
            .asSequence()
            .filter { host -> host != localHost }
            .map { host -> "$subnet.$host" }

    }

    /**
     * 仅为已校验的同网段 HTTP 端点建立连接，保留系统对底层网络的访问限制。
     *
     * @param url Ktor 实际准备发送的请求地址，连接前再次校验目标。
     * @return 由单次 Ktor 调用负责关闭的连接，不修改进程或系统的默认网络。
     */
    fun openConnection(
        url: URL,
    ): HttpURLConnection {

        check(!isBlocked) { "Wi-Fi 直连受限，请检查 VPN 的局域网规则和本地代理。" }
        require(url.protocol == "http" && containsPeer(host = url.host)) { "目标设备不在当前 Wi-Fi 网段" }
        return network.openConnection(url, Proxy.NO_PROXY) as HttpURLConnection

    }

}

/** 统一从默认网络与 Wi-Fi 回调提取私网发现所需的接口和 IPv4 前缀。 */
internal fun LinkProperties.toWifiRoute(
    network: Network,
): LocalSendWifiRoute? {

    val localAddress = linkAddresses.firstOrNull { linkAddress ->

        linkAddress.address is Inet4Address && !linkAddress.address.isLoopbackAddress && linkAddress.prefixLength > 0

    } ?: return null
    return LocalSendWifiRoute(
        network = network,
        localAddress = localAddress,
        interfaceName = interfaceName ?: return null,
    )

}
