package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Result
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow

/** 空列表在首个周期补查一次，之后按设备过期周期限频；收到任一有效设备后停止空列表重试。 */
internal fun shouldRetryEmptyDiscovery(
    consecutiveEmptyRounds: Int,
): Boolean {

    val retryInterval = LOCAL_SEND_PEER_EXPIRATION_MILLIS / LOCAL_SEND_DISCOVERY_INTERVAL_MILLIS
    return consecutiveEmptyRounds > 0 && (consecutiveEmptyRounds - 1) % retryInterval == 0L

}

/** 已知设备还须匹配标识，首次发现则由响应提供标识。 */
internal fun Peer.matchesEndpoint(
    targetPeer: Peer,
): Boolean = ip == targetPeer.ip && port == targetPeer.port && fingerprint.isNotBlank() &&
    (targetPeer.fingerprint.isBlank() || fingerprint == targetPeer.fingerprint)

/**
 * 通过 LocalSend v2 的 info 和 register 完成双向发现。先只读核验，再通过同一路径发送本机公告。
 * 一个地址不响应不会中断其余地址，已核验的设备也不因反向注册失败而消失。
 *
 * @param addresses 当前私有 Wi-Fi 内的候选地址，不包含本机。
 * @param knownPeers 本轮开始前已由公告或注册发现的设备。
 * @param localFingerprint 本机安装标识，用于排除经代理返回的本机响应。
 * @param shouldFindNewPeers 启动、刷新或空列表重试时允许查询新设备，否则只保鲜将过期的设备。
 * @param resolveRoute 为当前端点选择一次路径，返回 null 时跳过该端点。
 * @param fetchPeerInfo 仅查询设备信息，非 LocalSend HTTP 响应返回 null。
 * @param isNetworkCurrent 读到回应后和注册前确认仍在原网络，切换期间不发送本机资料。
 * @param registerPeer 仅向核验通过的设备发送注册，失败不换路重发。
 * @return 经核验的设备流。收集方取消时停止本轮探测和注册。
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun discoverLocalSendPeers(
    addresses: Sequence<String>,
    knownPeers: List<Peer>,
    localFingerprint: String,
    shouldFindNewPeers: Boolean,
    resolveRoute: (Peer) -> LocalSendHttpRoute?,
    fetchPeerInfo: suspend (Peer, LocalSendHttpRoute) -> Peer?,
    isNetworkCurrent: () -> Boolean,
    registerPeer: suspend (Peer, LocalSendHttpRoute) -> Result<Peer, TransferError>,
): Flow<Peer> {

    // 主动刷新允许重试上轮失败的注册。定时保鲜只复核将过期的设备。
    val renewalDeadline = System.currentTimeMillis() - (LOCAL_SEND_PEER_EXPIRATION_MILLIS - 60_000L)
    val peersByAddress = knownPeers
        .filter { peer -> peer.port == DEFAULT_LISTEN_PORT }
        .associateBy { peer -> peer.ip }
    return addresses
        .filter { address ->

            val peer = peersByAddress[address]
            shouldFindNewPeers || (peer != null && peer.lastSeen <= renewalDeadline)

        }
        .asFlow()
        .flatMapMerge(concurrency = 8) { address ->

            flow {

                val targetPeer = peersByAddress[address] ?: Peer(
                    fingerprint = "",
                    alias = address,
                    ip = address,
                )
                val route = resolveRoute(targetPeer) ?: return@flow
                val peer = fetchPeerInfo(targetPeer, route) ?: return@flow
                if (!isNetworkCurrent() || peer.fingerprint == localFingerprint || !peer.matchesEndpoint(targetPeer = targetPeer)) return@flow

                // 先显示已确认的设备。对方的设备列表依赖 register，单独 GET /info 不会让对方发现本机。
                emit(peer)
                currentCoroutineContext().ensureActive()
                if (isNetworkCurrent()) registerPeer(peer, route)

            }

        }

}
