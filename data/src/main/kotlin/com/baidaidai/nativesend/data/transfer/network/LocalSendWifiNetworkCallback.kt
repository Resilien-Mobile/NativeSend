package com.baidaidai.nativesend.data.transfer.network

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import java.net.Inet4Address

/**
 * 仅在用户开启绕过 VPN 时观察非 VPN 的 Wi-Fi 网络。候选网络由 Android 回调线程串行维护。
 *
 * @param onRouteChanged 直连网络、地址或可用性变化时通知发现会话。没有可用网络时传入 null。
 */
internal class LocalSendWifiNetworkCallback(
    private val onRouteChanged: (LocalSendWifiRoute?) -> Unit,
) : ConnectivityManager.NetworkCallback() {

    // 多张 Wi-Fi 网卡同时存在时，保留先可用的链路，避免干扰当前批次。
    private val availableRoutes = linkedMapOf<Network, LocalSendWifiRoute>()
    private val blockedNetworks = mutableSetOf<Network>()
    private var publishedRoute: LocalSendWifiRoute? = null

    /** 仅从系统提供的链路快照提取本机地址，不在回调里同步查询连接管理器。 */
    override fun onLinkPropertiesChanged(
        network: Network,
        linkProperties: LinkProperties,
    ) {

        val interfaceName = linkProperties.interfaceName
        val localAddress = linkProperties.linkAddresses.firstOrNull { linkAddress ->

            linkAddress.address is Inet4Address && !linkAddress.address.isLoopbackAddress && linkAddress.prefixLength > 0

        }
        if (interfaceName == null || localAddress == null) {

            availableRoutes.remove(network)

        } else {

            availableRoutes[network] = LocalSendWifiRoute(
                network = network,
                localAddress = localAddress,
                interfaceName = interfaceName,
            )

        }
        publishAvailableRoute()

    }

    /** 系统阻止访问时保留网段信息，但不向已阻止的网络提交直连请求。 */
    override fun onBlockedStatusChanged(
        network: Network,
        blocked: Boolean,
    ) {

        if (blocked) blockedNetworks.add(network) else blockedNetworks.remove(network)
        publishAvailableRoute()

    }

    /** Wi-Fi 断开后丢弃旧地址，防止下一次传输沿用旧链路。 */
    override fun onLost(
        network: Network,
    ) {

        availableRoutes.remove(network)
        blockedNetworks.remove(network)
        publishAvailableRoute()

    }

    /** 仅向发现会话移交不可变的路由快照。 */
    private fun publishAvailableRoute() {

        val currentRoute = availableRoutes.values.firstOrNull { wifiRoute ->

            wifiRoute.network !in blockedNetworks

        }
            ?: availableRoutes.values
                .firstOrNull()
                ?.copy(isBlocked = true)
        if (currentRoute == publishedRoute) return
        publishedRoute = currentRoute
        onRouteChanged(currentRoute)

    }

}
