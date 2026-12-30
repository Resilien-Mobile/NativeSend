package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.peer.model.Peer
import io.ktor.util.AttributeKey
import java.net.HttpURLConnection
import java.net.URL

/**
 * 单次注册或整批发送使用的固定路径。组播只看 Wi-Fi 网卡，HTTP 可以使用本地 VPN 提供的代理。
 *
 * @property wifiRoute 本批次绑定的 Wi-Fi 快照。为空时沿用系统网络。
 * @property openProxyConnection 只为已选中的同网段目标打开连接，直连与系统路径均为空。
 * @property verifiedPeer 代理探测返回的设备。手动连接可直接采用，避免向未知端点提交本机信息。
 */
internal data class LocalSendHttpRoute(
    val wifiRoute: LocalSendWifiRoute?,
    val openProxyConnection: ((URL) -> HttpURLConnection)? = null,
    val verifiedPeer: Peer? = null,
)

/** 仅在当前 Ktor 请求内传递已选定的连接方式，不覆盖进程或其他批次的代理。 */
internal val vpnProxyConnectionKey = AttributeKey<(URL) -> HttpURLConnection>(name = "NativeSendVpnProxy")
