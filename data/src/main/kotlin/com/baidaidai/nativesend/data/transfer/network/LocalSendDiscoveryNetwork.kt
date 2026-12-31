package com.baidaidai.nativesend.data.transfer.network

import android.net.Network
import java.net.Proxy

/**
 * 发现会话所处的网络。普通 Wi-Fi 只提供本地网段，不会因此绑定套接字或绕过系统路由。
 *
 * @property defaultNetwork 系统默认网络，用于识别切网并丢弃旧请求。
 * @property wifiRoute 可用于发现的 Wi-Fi 地址和网段，无有效 Wi-Fi 时为空。
 * @property useSystemRoute 使用系统默认路径，不允许绑定底层 Wi-Fi 或指定 VPN 代理。
 * @property localProxy 已获授权的 VPN 本地代理，代理上线或更换时触发重新发现。
 */
internal data class LocalSendDiscoveryNetwork(
    val defaultNetwork: Network?,
    val wifiRoute: LocalSendWifiRoute?,
    val useSystemRoute: Boolean,
    val localProxy: Proxy? = null,
) {

    /** 比较真实局域网链路，避免 VPN 状态改变时抹掉同一 Wi-Fi 上已注册的设备。 */
    val localNetwork: Network?
        get() = wifiRoute?.network ?: defaultNetwork

    /** 只有用户授权且网络条件命中时才允许将请求绑定到 Wi-Fi。 */
    val boundWifiRoute: LocalSendWifiRoute?
        get() = wifiRoute.takeUnless { useSystemRoute }

}
