package com.baidaidai.nativesend.ui.component.settingScreen

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.settings.SettingListItem
import com.baidaidai.nativesend.ui.component.common.settings.SettingRow
import com.baidaidai.nativesend.ui.component.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.component.common.settings.SettingsGroup

/**
 * 展示本机在局域网中的身份、监听端口、直连偏好与接收开关。
 *
 * @param modifier 应用于设备与网络分组。
 * @param appSettings 已保存的设备信息、网络偏好与接收策略。
 * @param localIpAddress 系统分配的局域网 IPv4 地址，仅展示，不写入偏好。无地址时为 null。
 * @param onEditAlias 点击设备名称时请求编辑本机显示名称。
 * @param onEditPort 点击网络端口时请求编辑监听端口。
 * @param onUpdateVpnBypassEnabled 用户切换绕过 VPN 开关时提交新的局域网直连偏好。
 * @param onReceiveEnabledChange 用户切换接收开关时提交新的接收偏好。
 */
@Composable
fun DeviceNetworkSettings(
    modifier: Modifier = Modifier,
    appSettings: AppSettings,
    localIpAddress: String?,
    onEditAlias: () -> Unit,
    onEditPort: () -> Unit,
    onUpdateVpnBypassEnabled: (Boolean) -> Unit,
    onReceiveEnabledChange: (Boolean) -> Unit,
) {

    // 只在关闭接收会连带停止服务时提示。
    val receiveDescription = if (appSettings.isForegroundServiceEnabled) {

        "关闭接收将停止前台服务"

    } else {

        null

    }

    SettingsGroup(
        title = "设备与网络",
        items = listOf(
            {

                SettingRow(
                    iconRes = R.drawable.material_symbols_smartphone,
                    title = "设备名称",
                    subtitle = appSettings.alias,
                    onClick = onEditAlias,
                )

            },
            {

                SettingListItem(
                    iconRes = R.drawable.material_symbols_link,
                    title = "本机内网 IP",
                    subtitle = localIpAddress ?: "未连接局域网",
                )

            },
            {

                SettingRow(
                    iconRes = R.drawable.material_symbols_router,
                    title = "网络端口",
                    subtitle = appSettings.port.toString(),
                    onClick = onEditPort,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_wifi,
                    title = "绕过 VPN",
                    subtitle = "直连受限时通过 VPN 本地代理发现设备和传输。未连接 VPN 时检测百度 DNS。",
                    checked = appSettings.isVpnBypassEnabled,
                    onCheckedChange = onUpdateVpnBypassEnabled,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_download,
                    title = "允许接收文件",
                    subtitle = receiveDescription,
                    checked = appSettings.isReceiveEnabled,
                    onCheckedChange = onReceiveEnabledChange,
                )

            },
        ),
        modifier = modifier
    )

}

/** 预览前台服务开启时接收开关的联动提示。 */
@Preview(showBackground = true)
@Composable
private fun DeviceNetworkSettingsPreview() {

    MaterialTheme {

        DeviceNetworkSettings(
            appSettings = AppSettings(
                alias = "我的手机",
                isForegroundServiceEnabled = true,
            ),
            localIpAddress = "192.168.1.12",
            onEditAlias = {},
            onEditPort = {},
            onUpdateVpnBypassEnabled = {},
            onReceiveEnabledChange = {},
        )

    }

}
