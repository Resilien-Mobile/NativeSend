package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.data.diagnostic.repository.InMemoryDiagnosticLogRepository
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 在 JVM 上验证 Mac 的设备信息、手机回传的注册资料和双向发现后的设备列表。 */
class LocalSendProtocolCodecTest {

    // 手机使用自定义监听端口，Mac 仍使用 LocalSend 默认端口。
    private val phoneIpAddress = "192.168.1.4"
    private val macIpAddress = "192.168.1.5"
    private val protocolCodec = LocalSendProtocolCodec(
        loadAppSettings = {
            AppSettings(
                alias = "NativeSend",
                port = 53318,
            )
        },
        loadLocalDeviceFingerprint = { "phone-fingerprint" },
    )

    /** Mac 上的 LocalSend 1.18.2 在 /info 中省略协议和端口，回连应采用 HTTP 和 53317。 */
    @Test
    fun macDeviceInfoWithoutProtocolOrPortUsesDefaultHttpEndpoint() {

        val deviceInfo = createMacDeviceInfo()
        assertTrue(protocolCodec.isLocalSendDeviceInfo(deviceInfo = deviceInfo))
        assertTrue(protocolCodec.supportsHttp(deviceInfo = deviceInfo))

        val macPeer = protocolCodec.decodePeerInfo(
            deviceInfo = deviceInfo,
            remoteIpAddress = macIpAddress,
        )
        assertEquals("mac-fingerprint", macPeer.fingerprint)
        assertEquals("macOS", macPeer.deviceModel)
        assertEquals("desktop", macPeer.deviceType)
        assertEquals(53317, macPeer.port)

        val registrationUrl = protocolCodec.createPeerRouteUrl(
            targetPeer = macPeer,
            routeName = "register",
        )
        assertEquals("http://$macIpAddress:53317/api/localsend/v2/register", registrationUrl.toString())

    }

    /** 对端显式声明 HTTPS 时，不能按省略协议的 HTTP 设备处理。 */
    @Test
    fun explicitHttpsIsIncompatibleWithHttpDiscovery() {

        val deviceInfo = createMacDeviceInfo()
            .put("protocol", "https")
        assertFalse(protocolCodec.supportsHttp(deviceInfo = deviceInfo))

    }

    /** 只有版本、名称和标识齐全的设备才允许进入主动注册流程。 */
    @Test
    fun missingOrBlankIdentityFieldsRejectActiveDiscovery() {

        listOf("version", "alias", "fingerprint").forEach { field ->

            val deviceInfo = createMacDeviceInfo()
            deviceInfo.remove(field)
            assertFalse(field, protocolCodec.isLocalSendDeviceInfo(deviceInfo = deviceInfo))

            deviceInfo.put(field, " ")
            assertFalse(field, protocolCodec.isLocalSendDeviceInfo(deviceInfo = deviceInfo))

        }

    }

    /** 注册时必须声明手机的实际监听端口，让 Mac 可以按公告地址反向连接。 */
    @Test
    fun phoneRegistrationAdvertisesCustomListenPort() {

        val registration = protocolCodec.createLocalDeviceInfo()
        assertEquals("NativeSend", registration.getString("alias"))
        assertEquals("phone-fingerprint", registration.getString("fingerprint"))
        assertEquals("http", registration.getString("protocol"))
        assertEquals(53318, registration.getInt("port"))

    }

    /** 组播和 HTTP 同时发现同一台 Mac 时，保留最新地址并忽略本机回送的公告。 */
    @Test
    fun repeatedDiscoveryKeepsLatestPeerAndIgnoresLocalIdentity() {

        val transferStateStore = LocalSendTransferStateStore(
            diagnostics = LocalSendDiagnostics(repository = InMemoryDiagnosticLogRepository()),
        )
        transferStateStore.markServerStarted(
            localIpAddress = phoneIpAddress,
            deviceFingerprint = "phone-fingerprint",
        )
        val macPeer = protocolCodec.decodePeerInfo(
            deviceInfo = createMacDeviceInfo(),
            remoteIpAddress = macIpAddress,
        )
        val updatedMacPeer = macPeer.copy(ip = "192.168.1.6")
        val phonePeer = protocolCodec.decodePeerInfo(
            deviceInfo = protocolCodec.createLocalDeviceInfo(),
            remoteIpAddress = phoneIpAddress,
        )

        transferStateStore.rememberDiscoveredPeer(discoveredPeer = macPeer)
        transferStateStore.rememberDiscoveredPeer(discoveredPeer = updatedMacPeer)
        transferStateStore.rememberDiscoveredPeer(discoveredPeer = phonePeer)
        assertEquals(listOf(updatedMacPeer), transferStateStore.transferState.value.peers)

    }

    /** 每次创建独立的脱敏响应，保留 macOS 实测返回的字段和协议版本。 */
    private fun createMacDeviceInfo(): JSONObject = JSONObject(
        """
        {
            "alias": "Mac",
            "version": "2.2",
            "fingerprint": "mac-fingerprint",
            "deviceModel": "macOS",
            "deviceType": "desktop",
            "download": false
        }
        """.trimIndent(),
    )

}
