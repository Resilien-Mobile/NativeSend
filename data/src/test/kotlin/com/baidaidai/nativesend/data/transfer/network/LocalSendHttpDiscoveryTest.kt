package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 在 JVM 上用可控的设备响应验证双向发现，不访问真实网络或 Android 系统服务。 */
class LocalSendHttpDiscoveryTest {

    // 手机与同一局域网内的 Mac
    private val phoneFingerprint = "phone-fingerprint"
    private val macPeer = Peer(
        fingerprint = "mac-fingerprint",
        alias = "Mac",
        ip = "192.168.1.5",
    )
    private val systemRoute = LocalSendHttpRoute(wifiRoute = null)

    /** 未开启 VPN 时，系统路由仍能查询 Mac，随后向已确认的 Mac 注册手机。 */
    @Test
    fun systemRouteDiscoversMacAndRegistersPhone() = runBlocking {

        val requests = mutableListOf<String>()
        val discoveredPeers = collectDiscoveredPeers(
            fetchPeerInfo = { targetPeer, route ->

                assertSame(systemRoute, route)
                assertEquals(macPeer.ip, targetPeer.ip)
                assertEquals(macPeer.port, targetPeer.port)
                requests.add("info")
                macPeer

            },
            registerPeer = { verifiedPeer, route ->

                assertSame(systemRoute, route)
                assertEquals(macPeer, verifiedPeer)
                requests.add("register")
                Ok(value = verifiedPeer)

            },
        )
        assertEquals(listOf("info", "register"), requests)
        assertEquals(listOf(macPeer), discoveredPeers)

    }

    /** 模拟 VPN 已提供回环代理，注册必须沿用查询时的同一路由及连接工厂。 */
    @Test
    fun registrationReusesVerifiedProxyRoute() = runBlocking {

        val proxyRoute = LocalSendHttpRoute(
            wifiRoute = null,
            openProxyConnection = { throw AssertionError("单测不应建立真实连接") },
        )
        var registrationCount = 0
        val discoveredPeers = collectDiscoveredPeers(
            resolveRoute = { proxyRoute },
            fetchPeerInfo = { _, route ->

                assertSame(proxyRoute, route)
                macPeer

            },
            registerPeer = { verifiedPeer, route ->

                assertSame(proxyRoute, route)
                assertSame(proxyRoute.openProxyConnection, route.openProxyConnection)
                assertEquals(macPeer, verifiedPeer)
                registrationCount += 1
                Ok(value = verifiedPeer)

            },
        )
        assertEquals(1, registrationCount)
        assertEquals(listOf(macPeer), discoveredPeers)

    }

    /** 系统没有提供可用路径时，不得向该地址查询或注册。 */
    @Test
    fun missingRouteSkipsBothRequests() = runBlocking {

        val discoveredPeers = collectDiscoveredPeers(resolveRoute = { null })
        assertTrue(discoveredPeers.isEmpty())

    }

    /** 未响应、本机回送、空标识和不同地址或端口均不能触发注册。 */
    @Test
    fun invalidInfoNeverDisclosesPhoneIdentity() = runBlocking {

        val invalidResponses = listOf(
            null,
            macPeer.copy(fingerprint = phoneFingerprint),
            macPeer.copy(fingerprint = " "),
            macPeer.copy(ip = "192.168.1.6"),
            macPeer.copy(port = macPeer.port + 1),
        )
        invalidResponses.forEach { response ->

            val discoveredPeers = collectDiscoveredPeers(fetchPeerInfo = { _, _ -> response })
            assertTrue("意外接受了设备信息 $response", discoveredPeers.isEmpty())

        }

    }

    /** 旧地址被其他设备复用时，不能用新标识为原设备续期或发起注册。 */
    @Test
    fun renewalRejectsChangedFingerprint() = runBlocking {

        val expiringPeer = macPeer.copy(
            lastSeen = System.currentTimeMillis() - LOCAL_SEND_PEER_EXPIRATION_MILLIS + 30_000L,
        )
        var hasRequestedInfo = false
        val discoveredPeers = collectDiscoveredPeers(
            knownPeers = listOf(expiringPeer),
            shouldFindNewPeers = false,
            fetchPeerInfo = { _, _ ->

                hasRequestedInfo = true
                macPeer.copy(fingerprint = "another-device")

            },
        )
        assertTrue(hasRequestedInfo)
        assertTrue(discoveredPeers.isEmpty())

    }

    /** 对端未完成反向注册时，本机仍应显示已通过信息校验的 Mac。 */
    @Test
    fun failedRegistrationKeepsVerifiedPeerVisible() = runBlocking {

        var hasAttemptedRegistration = false
        val discoveredPeers = collectDiscoveredPeers(
            fetchPeerInfo = { _, _ -> macPeer },
            registerPeer = { _, _ ->

                hasAttemptedRegistration = true
                Err(error = TransferError(message = "对端拒绝注册"))

            },
        )
        assertTrue(hasAttemptedRegistration)
        assertEquals(listOf(macPeer), discoveredPeers)

    }

    /** 取消发现时终止正在等待的查询，不再向旧网络注册。 */
    @Test
    fun cancellationStopsInFlightDiscovery() = runBlocking {

        val queryStarted = CompletableDeferred<Unit>()
        val queryFinished = CompletableDeferred<Unit>()
        withTimeout(timeMillis = 5_000L) {

            val discovery = launch {

                collectDiscoveredPeers(
                    fetchPeerInfo = { _, _ ->

                        queryStarted.complete(Unit)
                        try {

                            awaitCancellation()

                        } finally {

                            queryFinished.complete(Unit)

                        }

                    },
                )

            }
            queryStarted.await()
            discovery.cancelAndJoin()
            assertTrue(discovery.isCancelled)
            assertTrue(queryFinished.isCompleted)

        }

    }

    /** 切换网络后，即使旧请求返回了有效响应也不能对同地址的新设备执行注册。 */
    @Test
    fun networkChangeAfterInfoPreventsRegistration() = runBlocking {

        var isNetworkCurrent = true
        val peers = collectDiscoveredPeers(
            fetchPeerInfo = { _, _ ->

                isNetworkCurrent = false
                macPeer

            },
            isNetworkCurrent = { isNetworkCurrent },
        )
        assertTrue(peers.isEmpty())

    }

    /** 启动时 Mac 还未打开，首次空列表应自动补查，后续按过期周期限频。 */
    @Test
    fun retriesEmptyDiscoveryWithoutRepeatingEveryAnnouncement() {

        val retryRounds = (0..13).filter { round ->

            shouldRetryEmptyDiscovery(consecutiveEmptyRounds = round)

        }
        assertEquals(listOf(1, 7, 13), retryRounds)

    }

    /** Mac 重启或初次注册失败后，用户刷新可立即重建双向可见性。 */
    @Test
    fun manualRefreshCanRegisterFreshPeerAgain() = runBlocking {

        var registeredPeer: Peer? = null
        collectDiscoveredPeers(
            knownPeers = listOf(macPeer),
            shouldFindNewPeers = true,
            fetchPeerInfo = { _, _ -> macPeer },
            registerPeer = { peer, _ ->

                registeredPeer = peer
                Ok(value = peer)

            },
        )
        assertEquals(macPeer, registeredPeer)

    }

    /** 定时保鲜跳过刚刚收到过公告的设备。 */
    @Test
    fun periodicRenewalSkipsFreshPeers() = runBlocking {

        val discoveredPeers = collectDiscoveredPeers(
            knownPeers = listOf(macPeer),
            shouldFindNewPeers = false,
        )
        assertTrue(discoveredPeers.isEmpty())

    }

    /** 只提供一台候选设备，未明确配置的网络操作一旦发生就令用例失败。 */
    private suspend fun collectDiscoveredPeers(
        knownPeers: List<Peer> = emptyList(),
        shouldFindNewPeers: Boolean = true,
        resolveRoute: (Peer) -> LocalSendHttpRoute? = { systemRoute },
        fetchPeerInfo: suspend (Peer, LocalSendHttpRoute) -> Peer? = { _, _ ->
            throw AssertionError("不应查询设备信息")
        },
        isNetworkCurrent: () -> Boolean = { true },
        registerPeer: suspend (Peer, LocalSendHttpRoute) -> Result<Peer, TransferError> = { _, _ ->
            throw AssertionError("不应发送本机注册资料")
        },
    ): List<Peer> = discoverLocalSendPeers(
        addresses = sequenceOf(macPeer.ip),
        knownPeers = knownPeers,
        localFingerprint = phoneFingerprint,
        shouldFindNewPeers = shouldFindNewPeers,
        resolveRoute = resolveRoute,
        fetchPeerInfo = fetchPeerInfo,
        isNetworkCurrent = isNetworkCurrent,
        registerPeer = registerPeer,
    )
        .toList()

}
