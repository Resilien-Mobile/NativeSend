package com.baidaidai.nativesend.data.transfer.network

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.onErr
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * 根据系统回调维护可用链路。发现只订阅 Wi-Fi，设置页还可从以太网快照读取地址。
 *
 * @param onRouteChanged 连接、地址或可用性变化时通知订阅者。没有可用网络时传入 null。
 */
internal class LocalSendWifiNetworkCallback(
    private val onRouteChanged: (LocalSendWifiRoute?) -> Unit,
) : ConnectivityManager.NetworkCallback() {

    // 多张网卡同时存在时，保留先可用的链路，避免干扰当前批次。
    private val availableRoutes = linkedMapOf<Network, LocalSendWifiRoute>()
    private val blockedNetworks = mutableSetOf<Network>()
    private var publishedRoute: LocalSendWifiRoute? = null

    /** 仅从系统提供的链路快照提取本机地址，不在回调里同步查询连接管理器。 */
    override fun onLinkPropertiesChanged(
        network: Network,
        linkProperties: LinkProperties,
    ) {

        val wifiRoute = linkProperties.toWifiRoute(network = network)
        if (wifiRoute == null) {

            availableRoutes.remove(network)

        } else {

            availableRoutes[network] = wifiRoute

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

    /** 断开后丢弃旧地址，防止下一次传输沿用旧链路。 */
    override fun onLost(
        network: Network,
    ) {

        availableRoutes.remove(network)
        blockedNetworks.remove(network)
        publishAvailableRoute()

    }

    /** 仅向订阅者移交不可变的路由快照。 */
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

/**
 * 设置页独立观察本机内网地址。默认网络可能是 VPN，接收服务也可能尚未启动，不能沿用其监听快照。
 *
 * ```kotlin
 * val localIpAddresses = connectivityManager.observeLocalIpAddress()
 * ```
 *
 * @return 收集期间当前 Wi-Fi 或以太网的 IPv4 地址，无地址时为 null。监听失败返回 [TransferError]。
 */
internal fun ConnectivityManager.observeLocalIpAddress(): Flow<Result<String?, TransferError>> = callbackFlow {

    // 被动监听物理局域网，即使系统屏蔽直连也只读取地址，不将该链路用于网络请求。
    val localNetworkRequest = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
        .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        .build()
    val addressCallback = LocalSendWifiNetworkCallback { localRoute ->

        trySend(Ok(value = localRoute?.localAddress?.address?.hostAddress))

    }
    trySend(Ok(value = null))
    catchingResult(
        mapError = { cause ->

            TransferError(
                title = "内网地址不可用",
                message = "无法监听本机网络变化",
                cause = cause,
            )

        },
    ) {

        registerNetworkCallback(localNetworkRequest, addressCallback)

    }
        .onErr { error ->

            trySend(Err(error = error))
            close()
            return@callbackFlow

        }
    awaitClose { unregisterNetworkCallback(addressCallback) }

}
