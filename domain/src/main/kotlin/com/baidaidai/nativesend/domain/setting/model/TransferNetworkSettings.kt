package com.baidaidai.nativesend.domain.setting.model

/**
 * 传输监听器启动时使用的网络配置。变更其中任一项都需要重建监听器。
 *
 * @property port 本机 LocalSend 监听端口。
 * @property isVpnBypassEnabled 是否允许检测 VPN 与 Fake-IP 并自动选择 Wi-Fi 直连。
 */
data class TransferNetworkSettings(
    val port: Int,
    val isVpnBypassEnabled: Boolean,
)
