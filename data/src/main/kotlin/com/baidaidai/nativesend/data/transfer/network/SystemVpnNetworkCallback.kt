package com.baidaidai.nativesend.data.transfer.network

import android.net.ConnectivityManager
import android.net.Network

/**
 * 记录 Android 向本应用报告的 VPN 网络，避免仅检查默认网络时漏掉分流 VPN。
 *
 * @param onVpnStatusChanged 系统回调线程串行通知首个 VPN 连上以及最后一个 VPN 断开。
 */
internal class SystemVpnNetworkCallback(
    private val onVpnStatusChanged: (Boolean) -> Unit,
) : ConnectivityManager.NetworkCallback() {

    private val connectedVpnNetworks = mutableSetOf<Network>()

    /** 即便 VPN 重连期间存在两条链路，也只在首次连接时切换。 */
    override fun onAvailable(
        network: Network,
    ) {

        if (connectedVpnNetworks.add(network) && connectedVpnNetworks.size == 1) onVpnStatusChanged(true)

    }

    /** 仍有其他 VPN 在线时保持当前选择。 */
    override fun onLost(
        network: Network,
    ) {

        if (connectedVpnNetworks.remove(network) && connectedVpnNetworks.isEmpty()) onVpnStatusChanged(false)

    }

}
