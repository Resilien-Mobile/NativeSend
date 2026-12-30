package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT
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
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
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
     * @return 可用的局域网快照，null 表示系统路径。切换默认网络时仍会通知发现组件。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRoutes(
        isVpnBypassEnabled: Boolean,
    ): Flow<LocalSendWifiRoute?> {

        val networkChanges = observeDefaultNetworkChanges()
        if (!isVpnBypassEnabled) return networkChanges.map { null }
        return combine(networkChanges, observeSystemVpnStatus()) { _, isVpnConnected ->

            isVpnConnected

        }
            .mapLatest { isVpnConnected ->

                if (!isVpnConnected) delay(timeMillis = 250)
                isVpnConnected || isDefaultNetworkVpn() || fakeIpDnsDetector.isFakeIpDetected()

            }
            .distinctUntilChanged { previous, current -> previous && current }
            .flatMapLatest { shouldObserveWifi ->

                if (shouldObserveWifi) observeWifiRoute() else flowOf(null)

            }

    }

    /**
     * 组播受限时，通过当前 VPN 的本机代理查找 LocalSend。只请求默认端口的设备信息。
     * 网络重建和主动刷新允许发现新地址，周期保鲜只询问快过期的已知设备。
     *
     * @param wifiRoute 已经用户授权的私网快照，没有合适的网络时不发请求。
     * @param knownPeers 当前网络下已发现的设备。
     * @param shouldFindNewPeers 是否允许补充未知设备。
     * @param fetchPeerInfo 只执行无正文的短时 GET /info。没有可用的 LocalSend 服务时返回 null。
     * @return 通过协议和端点校验的设备，按响应顺序发布。取消收集会取消在途请求。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun discoverHttpPeers(
        wifiRoute: LocalSendWifiRoute,
        knownPeers: List<Peer>,
        shouldFindNewPeers: Boolean,
        fetchPeerInfo: suspend (Peer, LocalSendHttpRoute) -> Peer?,
    ): Flow<Peer> {

        if (!vpnProxyAdapter.hasLocalProxy()) return emptyFlow()

        // 普通公告持续更新的设备无需重复探测。只在过期前的最后一分钟检查仍在线的设备。
        val renewalDeadline = System.currentTimeMillis() - (LOCAL_SEND_PEER_EXPIRATION_MILLIS - 60_000L)
        val peersByAddress = knownPeers
            .filter { peer -> peer.port == DEFAULT_LISTEN_PORT }
            .associateBy { peer -> peer.ip }
        return wifiRoute
            .localDiscoveryAddresses()
            .filter { address ->

                val peer = peersByAddress[address]
                if (peer == null) shouldFindNewPeers else peer.lastSeen <= renewalDeadline

            }
            .asFlow()
            .flatMapMerge(concurrency = 8) { address ->

                flow {

                    val targetPeer = peersByAddress[address] ?: Peer(
                        fingerprint = "",
                        alias = address,
                        ip = address,
                    )
                    val route = vpnProxyAdapter.resolveRoute(
                        wifiRoute = wifiRoute,
                        targetPeer = targetPeer,
                    ) ?: return@flow
                    val peer = fetchPeerInfo(targetPeer, route) ?: return@flow
                    if (peer.matchesEndpoint(targetPeer = targetPeer)) emit(peer)

                }

            }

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

    /** 设备标识仅用于核对发现结果，不作为 HTTP 对端的加密身份证明。 */
    private fun Peer.matchesEndpoint(
        targetPeer: Peer,
    ): Boolean = ip == targetPeer.ip && port == targetPeer.port && fingerprint.isNotBlank() &&
        (targetPeer.fingerprint.isBlank() || fingerprint == targetPeer.fingerprint)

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
