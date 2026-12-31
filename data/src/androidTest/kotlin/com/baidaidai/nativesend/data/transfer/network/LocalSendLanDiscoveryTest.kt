package com.baidaidai.nativesend.data.transfer.network

import android.net.ConnectivityManager
import androidx.test.platform.app.InstrumentationRegistry
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.validListenPorts
import com.github.michaelbull.result.getOrElse
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 真机与 Mac 的局域网双向发现回归。运行前保持手机上的 NativeSend Release 和同一 Wi-Fi 下的 LocalSend 在线。
 * 通过 AndroidJUnitRunner 指定唯一的 Mac 昵称 peerAlias、手机监听端口 phonePort 和 discoveryPath。
 * system 使用系统默认网络，proxy 要求当前 VPN 提供本机代理。测试不会修改系统设置。
 */
class LocalSendLanDiscoveryTest {

    /** 不提供目标 IP，核对发现路径以及指定 Mac 对手机注册请求的实际响应。 */
    @Test
    fun discoverMacAndRegisterRunningPhone() {

        val arguments = InstrumentationRegistry.getArguments()
        val peerAlias = arguments.getString("peerAlias").orEmpty()
        val phonePort = arguments.getString("phonePort").orEmpty()
        val discoveryPath = arguments.getString("discoveryPath").orEmpty()
        assumeTrue(
            "需指定 peerAlias、phonePort 和 discoveryPath 才执行真机互联测试",
            peerAlias.isNotBlank() && phonePort.isNotBlank() && discoveryPath.isNotBlank(),
        )
        require(discoveryPath == "system" || discoveryPath == "proxy")
        val listenPort = phonePort.toInt()
        require(listenPort in validListenPorts)

        runBlocking(context = Dispatchers.IO) {

            withTimeout(timeMillis = 55_000L) {

                verifyDiscovery(
                    peerAlias = peerAlias,
                    phonePort = listenPort,
                    expectsProxy = discoveryPath == "proxy",
                )

            }

        }

    }

    /** 从正在监听的 Release 取得本机身份，避免测试包向 Mac 注册第二台虚构设备。 */
    private fun readPhoneIdentity(
        phonePort: Int,
    ): JSONObject {

        val endpoint = URL("http://127.0.0.1:$phonePort/api/localsend/v2/info")
        val connection = endpoint.openConnection(Proxy.NO_PROXY) as HttpURLConnection
        try {

            connection.instanceFollowRedirects = false
            connection.connectTimeout = 2_000
            connection.readTimeout = 3_000
            assertEquals(HttpURLConnection.HTTP_OK, connection.responseCode)
            val response = connection.inputStream
                .bufferedReader(charset = Charsets.UTF_8)
                .use { reader -> reader.readText() }
            val deviceInfo = JSONObject(response)
            assertEquals(phonePort, deviceInfo.getInt("port"))
            assertEquals("http", deviceInfo.getString("protocol"))
            assertTrue(deviceInfo.getString("alias").isNotBlank())
            assertTrue(deviceInfo.getString("fingerprint").isNotBlank())
            return deviceInfo

        } finally {

            connection.disconnect()

        }

    }

    /** 使用实际网络回调等待指定路径就绪，结束后释放本次测试独占的 HTTP 客户端。 */
    private suspend fun verifyDiscovery(
        peerAlias: String,
        phonePort: Int,
        expectsProxy: Boolean,
    ) {

        val phoneIdentity = readPhoneIdentity(phonePort = phonePort)
        val phoneFingerprint = phoneIdentity.getString("fingerprint")
        val phoneSettings = AppSettings(
            alias = phoneIdentity.getString("alias"),
            port = phoneIdentity.getInt("port"),
        )
        val applicationContext = InstrumentationRegistry
            .getInstrumentation()
            .targetContext
        val networkAdapter = LocalSendNetworkAdapter(
            context = applicationContext,
            vpnProxyAdapter = LocalSendVpnProxyAdapter(context = applicationContext),
        )
        val discoveryNetwork = withTimeout(timeMillis = 10_000L) {

            networkAdapter
                .observeRoutes(isVpnBypassEnabled = expectsProxy)
                .first { network ->
                    network.wifiRoute != null && (!expectsProxy || network.localProxy != null)
                }

        }
        assertEquals(!expectsProxy, discoveryNetwork.useSystemRoute)
        assertEquals(expectsProxy, discoveryNetwork.boundWifiRoute != null)
        assertEquals(expectsProxy, discoveryNetwork.localProxy != null)

        // 即使默认网络是 VPN，设置页仍应显示与发现所用物理网卡一致的 IPv4 地址。
        val localIpAddress = withTimeout(timeMillis = 5_000L) {

            applicationContext
                .getSystemService(ConnectivityManager::class.java)
                .observeLocalIpAddress()
                .map { addressResult ->

                    addressResult.getOrElse { error -> throw AssertionError(error.message) }

                }
                .first { address -> address != null }

        }
        assertEquals(requireNotNull(discoveryNetwork.wifiRoute).localAddress.address.hostAddress, localIpAddress)

        val httpTransport = LocalSendHttpTransport(
            protocolCodec = LocalSendProtocolCodec(
                loadAppSettings = { phoneSettings },
                loadLocalDeviceFingerprint = { phoneFingerprint },
            ),
            networkAdapter = networkAdapter,
        )
        try {

            httpTransport.openPeerConnections()
            // 模拟本机代理晚于 Wi-Fi 上线。第二次回调带来等值但不同实例的链路。
            if (expectsProxy) {

                val initialRoute = requireNotNull(discoveryNetwork.boundWifiRoute).copy()
                httpTransport.updateDiscoveryNetwork(
                    network = discoveryNetwork.copy(
                        wifiRoute = initialRoute,
                        localProxy = null,
                    ),
                )
                assertSame(initialRoute, httpTransport.wifiRoute)

            }
            val activeNetwork = requireNotNull(httpTransport.updateDiscoveryNetwork(network = discoveryNetwork))
            assertSame(httpTransport.wifiRoute, activeNetwork.boundWifiRoute)
            verifyRegistration(
                networkAdapter = networkAdapter,
                httpTransport = httpTransport,
                discoveryNetwork = activeNetwork,
                phoneFingerprint = phoneFingerprint,
                peerAlias = peerAlias,
            )

        } finally {

            httpTransport.closePeerConnections()
                .getOrElse { error -> throw AssertionError(error.message) }

        }

    }

    /** 发现流先发布设备再执行注册。两个结果都到达后立即取消其余查询，不等待整个网段完成。 */
    private suspend fun verifyRegistration(
        networkAdapter: LocalSendNetworkAdapter,
        httpTransport: LocalSendHttpTransport,
        discoveryNetwork: LocalSendDiscoveryNetwork,
        phoneFingerprint: String,
        peerAlias: String,
    ) = coroutineScope {

        val selectedRoute = CompletableDeferred<LocalSendHttpRoute>()
        val discoveredMac = CompletableDeferred<Peer>()
        val registeredMac = CompletableDeferred<Peer>()
        val discoveryJob = launch {

            networkAdapter
                .discoverHttpPeers(
                    discoveryNetwork = discoveryNetwork,
                    knownPeers = emptyList(),
                    localFingerprint = phoneFingerprint,
                    shouldFindNewPeers = true,
                    fetchPeerInfo = { targetPeer, route ->

                        // 只允许首个与指定昵称及端点匹配的 Mac 接收手机资料。
                        httpTransport
                            .findLocalSendPeer(
                                targetPeer = targetPeer,
                                httpRoute = route,
                            )
                            ?.takeIf { peer ->
                                peer.alias == peerAlias && peer.fingerprint != phoneFingerprint &&
                                    peer.matchesEndpoint(targetPeer = targetPeer) && selectedRoute.complete(route)
                            }

                    },
                    registerPeer = { verifiedPeer, route ->

                        assertEquals(peerAlias, verifiedPeer.alias)
                        assertSame(selectedRoute.await(), route)
                        assertSame(discoveryNetwork.boundWifiRoute, route.wifiRoute)
                        if (discoveryNetwork.useSystemRoute) {
                            assertNull(route.openProxyConnection)
                        } else {
                            assertNotNull(route.openProxyConnection)
                        }
                        val registration = httpTransport.registerPeerWithDeviceInfo(
                            targetPeer = verifiedPeer,
                            registrationRoute = route,
                        )
                        val registeredPeer = registration.getOrElse { error -> throw AssertionError(error.message) }
                        registeredMac.complete(registeredPeer)
                        registration

                    },
                )
                .collect { peer -> discoveredMac.complete(peer) }
            assertTrue("未发现指定 Mac", discoveredMac.isCompleted)
            assertTrue("未收到指定 Mac 的注册回应", registeredMac.isCompleted)

        }
        try {

            val discoveredPeer = discoveredMac.await()
            val registeredPeer = registeredMac.await()
            assertEquals(peerAlias, registeredPeer.alias)
            assertEquals(discoveredPeer.fingerprint, registeredPeer.fingerprint)
            assertEquals(discoveredPeer.ip, registeredPeer.ip)
            assertEquals(discoveredPeer.port, registeredPeer.port)

        } finally {

            discoveryJob.cancelAndJoin()

        }

    }

}
