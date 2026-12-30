package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.baidaidai.nativesend.domain.peer.model.Peer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import javax.inject.Inject

/**
 * 仅使用活动 VPN 向 Android 声明的本机 HTTP 代理。普通 Wi-Fi 代理、远程代理和 PAC 均不参与。
 *
 * @param context 用于核对 VPN 的当前网络及其代理端点，不读取代理应用配置。
 */
internal class LocalSendVpnProxyAdapter @Inject constructor(
    @ApplicationContext context: Context,
) {

    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)

    /** 只有当前默认 VPN 提供可用的本机代理时，才为局域网发现准备候选地址。 */
    fun hasLocalProxy(): Boolean {

        val vpnNetwork = connectivityManager.activeNetwork ?: return false
        return resolveLoopbackProxy(vpnNetwork = vpnNetwork) != null

    }

    /**
     * 为选定的私网设备固定 VPN、代理地址和目标端点，交由网络适配器先核对设备信息。
     * 每次打开连接前重验快照，VPN 或本地端口变化后连撤销请求也不能换路。
     *
     * @param wifiRoute 由当前 Wi-Fi 回调确认的本机地址及真实前缀。
     * @param targetPeer 用户手动指定或者已经发现的设备。
     * @return 可用于无正文探测的候选路径，无可信本地代理或目标不适用时返回 null。
     */
    fun resolveRoute(
        wifiRoute: LocalSendWifiRoute,
        targetPeer: Peer,
    ): LocalSendHttpRoute? {

        if (!wifiRoute.localAddress.address.isSiteLocalAddress ||
            !wifiRoute.containsPeer(
                host = targetPeer.ip,
                requirePrivateAddress = true,
            ) ||
            targetPeer.ip == wifiRoute.localAddress.address.hostAddress
        ) return null

        val vpnNetwork = connectivityManager.activeNetwork ?: return null
        val proxy = resolveLoopbackProxy(vpnNetwork = vpnNetwork) ?: return null
        return LocalSendHttpRoute(
            wifiRoute = wifiRoute,
            openProxyConnection = { url ->

                require(url.protocol == "http" && url.host == targetPeer.ip &&
                    (if (url.port == -1) url.defaultPort else url.port) == targetPeer.port
                ) { "代理目标与所选设备不一致" }

                check(connectivityManager.activeNetwork == vpnNetwork &&
                    resolveLoopbackProxy(vpnNetwork = vpnNetwork) == proxy &&
                    connectivityManager.getLinkProperties(wifiRoute.network)
                        ?.linkAddresses
                        ?.contains(wifiRoute.localAddress) == true
                ) { "VPN 或 Wi-Fi 已变化，请重新选择设备" }

                // 必须由系统回环路由交付给 VPN，不能再绑定 Wi-Fi，也不修改系统代理排除列表。
                url.openConnection(proxy) as HttpURLConnection

            },
        )

    }

    /**
     * 只解析活动 VPN 的静态回环地址，不猜端口，也不通过 DNS 解析代理主机。
     *
     * @param vpnNetwork 当前批次核验的 VPN 网络。
     * @return 系统声明的本机 HTTP 代理，未声明或格式不支持时返回 null。
     */
    private fun resolveLoopbackProxy(
        vpnNetwork: Network,
    ): Proxy? {

        val capabilities = connectivityManager.getNetworkCapabilities(vpnNetwork) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null
        val proxyInfo = connectivityManager.getLinkProperties(vpnNetwork)?.httpProxy ?: return null
        if (proxyInfo.pacFileUrl != android.net.Uri.EMPTY || proxyInfo.port !in 1..65535) return null
        val loopbackAddress = when (proxyInfo.host) {

            "127.0.0.1", "localhost" -> {

                InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

            }
            "::1", "[::1]" -> {

                InetAddress.getByAddress(ByteArray(size = 16).apply { this[15] = 1 })

            }
            else -> {

                return null

            }

        }
        return Proxy(
            Proxy.Type.HTTP,
            InetSocketAddress(loopbackAddress, proxyInfo.port),
        )

    }

}
