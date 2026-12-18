package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.ConnectivityManager
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

/**
 * 查询当前局域网地址与可加入组播的网卡，不持有监听器或设备列表。
 *
 * @param context 提供 ConnectivityManager 查询活动网络，调用方应传应用 Context。
 */
internal class LocalNetworkAddressResolver(
    private val context: Context,
) {

    /**
     * 优先返回活动网络的 IPv4 地址，再查可用网卡；平台查询失败由调用方转换为领域错误。
     *
     * @return 优先采用活动网络的非回环 IPv4，其次可用组播网卡 IPv4；未找到时为空字符串，平台查询异常交调用方处理。
     */
    fun resolveLocalIpAddress(): String {

        val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
        val activeNetworkAddress = connectivityManager
            ?.getLinkProperties(connectivityManager.activeNetwork)
            ?.linkAddresses
            ?.map { linkAddress ->

                linkAddress.address

            }
            ?.firstOrNull { networkAddress ->

                networkAddress is Inet4Address && !networkAddress.isLoopbackAddress

            }
        return activeNetworkAddress?.hostAddress ?: listMulticastNetworkInterfaces()
            .flatMap { networkInterface ->

                Collections.list(networkInterface.inetAddresses)

            }
            .firstOrNull { networkAddress ->

                networkAddress is Inet4Address && !networkAddress.isLoopbackAddress

            }
            ?.hostAddress
            .orEmpty()

    }

    /**
     * 列出已启用、非回环且支持组播的接口，保留多网卡发现能力。
     *
     * @return 当前已启动、非回环且支持组播的网卡列表；系统未返回接口时为空列表，不创建或占用套接字。
     */
    fun listMulticastNetworkInterfaces(): List<NetworkInterface> {

        val availableNetworkInterfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
        return Collections
            .list(availableNetworkInterfaces)
            .filter { networkInterface ->

                networkInterface.isUp && !networkInterface.isLoopback && networkInterface.supportsMulticast()

            }

    }

}
