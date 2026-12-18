package com.baidaidai.nativesend.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.BrandMark
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.VerticalSpacer
import com.baidaidai.nativesend.ui.components.common.receiveDirectoryLabel
import com.baidaidai.nativesend.ui.components.common.settings.SettingRow
import com.baidaidai.nativesend.ui.components.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.components.common.settings.SettingsGroup
import com.baidaidai.nativesend.ui.components.settingScreen.ReceiveModeSettings
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.baidaidai.nativesend.ui.uistate.SettingScreenDialog

/**
 * 按分组组合设备、接收与保存设置，直接观察偏好流并将修改交给设置 ViewModel。
 *
 * @param nativeSendSettingScreenViewModel 设置偏好、前台服务实际状态与修改动作的持有者。
 * @param contentPadding 根布局提供的内容避让，交给页面滚动容器处理顶部和随内容滚动的底部留白。
 */
@Composable
fun SettingScreen(
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    contentPadding: PaddingValues,
) {

    // 设置偏好与服务数据流
    val settingScreenPreferences by nativeSendSettingScreenViewModel.settingScreenPreferences.collectAsStateWithLifecycle()
    val isForegroundServiceRunning by nativeSendSettingScreenViewModel.isForegroundServiceRunning.collectAsStateWithLifecycle()

    // 可滚动的设置内容
    ScreenContent(contentPadding = contentPadding) {

        // 设备身份与监听入口
        SettingsGroup(
            title = "设备与网络",
            items = listOf(
                {

                    SettingRow(
                        iconRes = R.drawable.material_symbols_smartphone,
                        title = "设备名称",
                        subtitle = settingScreenPreferences.alias,
                        onClick = {

                            nativeSendSettingScreenViewModel.showDialog(dialog = SettingScreenDialog.Alias)

                        },
                    )

                },
                {

                    SettingRow(
                        iconRes = R.drawable.material_symbols_router,
                        title = "网络端口",
                        subtitle = settingScreenPreferences.port.toString(),
                        onClick = {

                            nativeSendSettingScreenViewModel.showDialog(dialog = SettingScreenDialog.Port)

                        },
                    )

                },
                {

                    SettingSwitch(
                        iconRes = R.drawable.material_symbols_download,
                        title = "允许接收文件",
                        subtitle = when {

                            settingScreenPreferences.isForegroundServiceEnabled -> "关闭接收时也会关闭前台服务"
                            settingScreenPreferences.shouldSaveAutomatically -> "收到文件后直接保存，无需逐次确认"
                            else -> "收到文件前仍需手动确认"

                        },
                        checked = settingScreenPreferences.isReceiveEnabled,
                        onCheckedChange = nativeSendSettingScreenViewModel::updateReceiveEnabled,
                    )

                },
            ),
        )
        // 接收策略与前台服务
        ReceiveModeSettings(
            appSettings = settingScreenPreferences,
            isForegroundServiceRunning = isForegroundServiceRunning,
            settingScreenActions = nativeSendSettingScreenViewModel,
        )
        // 保存位置与窗口行为
        SettingsGroup(
            title = "文件与传输",
            items = listOf(
                {

                    SettingRow(
                        iconRes = R.drawable.material_symbols_folder_open,
                        title = "保存位置",
                        subtitle = receiveDirectoryLabel(uri = settingScreenPreferences.saveTreeUri),
                        onClick = nativeSendSettingScreenViewModel::chooseReceiveDirectory,
                    )

                },
                {

                    SettingSwitch(
                        iconRes = R.drawable.material_symbols_smartphone,
                        title = "保持屏幕常亮",
                        subtitle = "应用打开时防止屏幕休眠",
                        checked = settingScreenPreferences.isKeepScreenOnEnabled,
                        onCheckedChange = nativeSendSettingScreenViewModel::updateKeepScreenOn,
                    )

                },
            ),
        )
        // 应用信息与品牌
        SettingsGroup(
            title = "关于",
            items = listOf(
                {

                    SettingRow(
                        iconRes = R.drawable.material_symbols_info,
                        title = "关于 NativeSend",
                        subtitle = "原生 Android · 兼容 LocalSend 协议",
                        onClick = {

                            nativeSendSettingScreenViewModel.showDialog(dialog = SettingScreenDialog.About)

                        },
                    )

                },
            ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {

            BrandMark(modifier = Modifier.size(size = 30.dp))
            VerticalSpacer(height = 8.dp)
            Text(
                text = "为身边的分享而生",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VerticalSpacer(height = 8.dp)
            Text(
                text = "NativeSend 1.0",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

        }

    }

}
