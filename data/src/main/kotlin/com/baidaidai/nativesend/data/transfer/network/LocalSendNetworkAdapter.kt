package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.getOrElse
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import org.json.JSONException

/**
 * 由 Hilt 组装的局域网适配器。自行观察网络环境，为发现和发送选择可用的局域网路径。
 *
 * @param context 观察当前应用可见的网络，订阅结束时释放所有回调。
 * @param vpnProxyAdapter 在活动 VPN 提供本地代理时，为 HTTP 发现、连接和发送提供候选路径。
 */
internal class LocalSendNetworkAdapter @Inject constructor(
    @ApplicationContext context: Context,
    private val vpnProxyAdapter: LocalSendVpnProxyAdapter,
) {

    // 系统路由与局域网发现
    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)
    private val fakeIpDnsDetector = FakeIpDnsDetector(context = context)

    /**
     * 关闭开关时只响应系统网络变化。检测到 VPN 后跳过 DNS，否则由 Fake-IP 决定是否观察 Wi-Fi。
     *
     * @param isVpnBypassEnabled 当前监听周期的用户授权。
     * @return 发现范围与实际绑定路径。普通 Wi-Fi 仍能发现同网段设备，所有连接沿用系统路由。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRoutes(
        isVpnBypassEnabled: Boolean,
    ): Flow<LocalSendDiscoveryNetwork> {

        val networkChanges = observeDefaultNetworkChanges()
        if (!isVpnBypassEnabled) return networkChanges.map { resolveDiscoveryNetwork(boundWifiRoute = null) }
        return combine(networkChanges, observeSystemVpnStatus()) { _, isVpnConnected ->

            isVpnConnected

        }
            .mapLatest { isVpnConnected ->

                if (!isVpnConnected) delay(timeMillis = 250)
                isVpnConnected || isDefaultNetworkVpn() || fakeIpDnsDetector.isFakeIpDetected()

            }
            .flatMapLatest { shouldObserveWifi ->

                if (shouldObserveWifi) observeWifiRoute() else flowOf(null)

            }
            .map { wifiRoute -> resolveDiscoveryNetwork(boundWifiRoute = wifiRoute) }

    }

    /** 将系统默认网段和用户授权的直连范围分开，VPN 虚拟网卡不能作为普通 Wi-Fi 发现范围。 */
    private fun resolveDiscoveryNetwork(
        boundWifiRoute: LocalSendWifiRoute?,
    ): LocalSendDiscoveryNetwork {

        val defaultNetwork = connectivityManager.activeNetwork
        return LocalSendDiscoveryNetwork(
            defaultNetwork = defaultNetwork,
            wifiRoute = boundWifiRoute ?: defaultNetwork?.let { network -> resolveDefaultWifi(network = network) },
            useSystemRoute = boundWifiRoute == null,
            localProxy = if (boundWifiRoute == null) null else vpnProxyAdapter.getLocalProxy(),
        )

    }

    /** 关闭直连时只允许在当前默认的非 VPN Wi-Fi 子网内补充发现。 */
    private fun resolveDefaultWifi(
        network: Network,
    ): LocalSendWifiRoute? {

        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
        ) return null
        return connectivityManager
            .getLinkProperties(network)
            ?.toWifiRoute(network = network)

    }

    /** 复核网络回调防抖期间的默认网络与 VPN 代理，防止向新链路上同地址的其他设备发送资料。 */
    fun isCurrentNetwork(
        discoveryNetwork: LocalSendDiscoveryNetwork,
    ): Boolean {

        if (connectivityManager.activeNetwork != discoveryNetwork.defaultNetwork) return false
        val wifiRoute = discoveryNetwork.wifiRoute ?: return false
        val properties = connectivityManager.getLinkProperties(wifiRoute.network) ?: return false
        if (wifiRoute.localAddress !in properties.linkAddresses) return false
        return discoveryNetwork.useSystemRoute || vpnProxyAdapter.getLocalProxy() == discoveryNetwork.localProxy

    }

    /**
     * 为同一轮发现固定网络范围和连接方式。系统阻止直连时只使用当前 VPN 声明的本机代理。
     *
     * @param discoveryNetwork 最近一次网络回调确定的 Wi-Fi 网段与代理。
     * @param knownPeers 当前网络下已发现的设备。
     * @param localFingerprint 本机标识，用于忽略自身响应。
     * @param shouldFindNewPeers 是否允许发现新设备。
     * @param fetchPeerInfo 只执行无正文的 GET /info。
     * @param registerPeer 向已核验端点回传本机公开信息。
     * @return 已通过协议和端点校验的对端。没有可用的局域网时不发出请求。
     */
    fun discoverHttpPeers(
        discoveryNetwork: LocalSendDiscoveryNetwork,
        knownPeers: List<Peer>,
        localFingerprint: String,
        shouldFindNewPeers: Boolean,
        fetchPeerInfo: suspend (Peer, LocalSendHttpRoute) -> Peer?,
        registerPeer: suspend (Peer, LocalSendHttpRoute) -> Result<Peer, TransferError>,
    ): Flow<Peer> {

        val wifiRoute = discoveryNetwork.wifiRoute ?: return emptyFlow()
        if (wifiRoute.isBlocked && discoveryNetwork.localProxy == null) return emptyFlow()
        return discoverLocalSendPeers(
            addresses = wifiRoute.localDiscoveryAddresses(),
            knownPeers = knownPeers,
            localFingerprint = localFingerprint,
            shouldFindNewPeers = shouldFindNewPeers,
            resolveRoute = { targetPeer ->

                when {

                    connectivityManager.activeNetwork != discoveryNetwork.defaultNetwork -> null
                    discoveryNetwork.useSystemRoute -> LocalSendHttpRoute(wifiRoute = null)
                    discoveryNetwork.localProxy != null -> vpnProxyAdapter.resolveRoute(
                        wifiRoute = wifiRoute,
                        targetPeer = targetPeer,
                    )
                    else -> LocalSendHttpRoute(wifiRoute = wifiRoute)

                }

            },
            fetchPeerInfo = fetchPeerInfo,
            isNetworkCurrent = { isCurrentNetwork(discoveryNetwork = discoveryNetwork) },
            registerPeer = registerPeer,
        )

    }

    // 主动连接与发送选路
    /**
     * 优先使用 Wi-Fi，仅当无正文探测受到网络限制时尝试 VPN 回环代理。
     * 代理地址随每次主动操作重新读取，绝不以已提交的文件、注册或撤销请求试错。
     *
     * @param targetPeer 用户选择的设备或手动输入的地址。
     * @param wifiRoute 当前 Wi-Fi 路由，未开启适配时为空。
     * @param fetchPeerInfo 只执行 GET /info，不能附带本机信息、文件元数据或 PIN。
     * @return 本批次固定路径。目标不符或代理不可达时返回错误，不再提交正文。
     */
    suspend fun resolveHttpRoute(
        targetPeer: Peer,
        wifiRoute: LocalSendWifiRoute?,
        fetchPeerInfo: suspend (LocalSendHttpRoute) -> Result<Peer, TransferError>,
    ): Result<LocalSendHttpRoute, TransferError> {

        if (wifiRoute == null || !wifiRoute.containsPeer(host = targetPeer.ip)) {

            return Ok(value = LocalSendHttpRoute(wifiRoute = null))

        }
        val directRoute = LocalSendHttpRoute(wifiRoute = wifiRoute)
        val proxyRoute = vpnProxyAdapter.resolveRoute(
            wifiRoute = wifiRoute,
            targetPeer = targetPeer,
        ) ?: return Ok(value = directRoute)

        // 只有连接层错误允许再次探测。对方已回复的 HTTP 错误不能触发换路。
        if (!wifiRoute.isBlocked) {

            val directPeer = fetchPeerInfo(directRoute)
                .getOrElse { error ->

                    if (!error.isNetworkAccessFailure()) return Err(error = error)
                    null

                }
            if (directPeer != null) {

                if (!directPeer.matchesEndpoint(targetPeer)) return Err(error = deviceMismatch())
                return Ok(value = directRoute)

            }

        }

        // 只核对实际可用的端点与已知设备标识，不推断 VPN 客户端的代理模式。
        val proxyPeer = fetchPeerInfo(proxyRoute)
            .getOrElse { error ->

                // 网络已变化或协议不兼容时保留具体原因，不将所有错误都归为代理模式。
                if (error.cause !is IOException && error.cause !is SecurityException && error.cause !is JSONException) {

                    return Err(error = error)

                }
                return Err(
                    error = error.copy(
                        message = "本地代理无法连接设备。请确认设备在线，且局域网规则允许直连。",
                    ),
                )

            }
        if (!proxyPeer.matchesEndpoint(targetPeer)) return Err(error = deviceMismatch())
        return Ok(value = proxyRoute.copy(verifiedPeer = proxyPeer))

    }

    /** 拒绝依据不同的设备回复继续提交传输清单。 */
    private fun deviceMismatch(): TransferError = TransferError(
        message = "设备信息已变化，请刷新后重新选择。使用 VPN 时请确认规则允许局域网直连。",
    )

    /** 只将被系统拒绝、连接中断或连接超时视为替代路径的候选条件。 */
    private fun TransferError.isNetworkAccessFailure(): Boolean =
        cause is SocketException || cause is SocketTimeoutException || cause is SecurityException

    // 网络监听与资源释放
    /** 仅观察非 VPN 的 Wi-Fi。局域网热点无需具备互联网访问能力。 */
    private fun observeWifiRoute(): Flow<LocalSendWifiRoute?> = callbackFlow {

        val wifiRequest = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val wifiCallback = LocalSendWifiNetworkCallback { wifiRoute ->

            trySend(wifiRoute)

        }
        trySend(null)
        connectivityManager.registerNetworkCallback(wifiRequest, wifiCallback)
        awaitClose { connectivityManager.unregisterNetworkCallback(wifiCallback) }

    }

    /** VPN 回调可能晚于默认网络通知，发起 DNS 查询前再核实本应用当前的默认链路。 */
    private fun isDefaultNetworkVpn(): Boolean = connectivityManager
        .getNetworkCapabilities(connectivityManager.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

    /** 默认链路或 DNS 配置更新时重新判定。没有默认网络时仍允许启动本地发现。 */
    private fun observeDefaultNetworkChanges(): Flow<Unit> = callbackFlow {

        val networkCallback = LocalSendNetworkCallback { trySend(Unit) }
        trySend(Unit)
        connectivityManager.registerDefaultNetworkCallback(networkCallback)
        awaitClose { connectivityManager.unregisterNetworkCallback(networkCallback) }

    }

    /** 被动观察系统已建立的 VPN，不发起连接，也不改变 VPN 的启停状态。 */
    private fun observeSystemVpnStatus(): Flow<Boolean> = callbackFlow {

        val vpnRequest = NetworkRequest.Builder()
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            .build()
        val vpnCallback = SystemVpnNetworkCallback { isConnected ->

            trySend(isConnected)

        }
        trySend(false)
        connectivityManager.registerNetworkCallback(vpnRequest, vpnCallback)
        awaitClose { connectivityManager.unregisterNetworkCallback(vpnCallback) }

    }

}
