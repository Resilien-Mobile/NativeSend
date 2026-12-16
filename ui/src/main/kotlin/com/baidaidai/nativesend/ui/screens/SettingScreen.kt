package com.baidaidai.nativesend.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.BrandMark
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.VerticalSpacer
import com.baidaidai.nativesend.ui.components.common.folderLabel
import com.baidaidai.nativesend.ui.components.common.settings.SettingRow
import com.baidaidai.nativesend.ui.components.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.components.common.settings.SettingsGroup
import com.baidaidai.nativesend.ui.components.settingScreen.ReceiveModeSettings
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState

@Composable
fun SettingScreen(
    appUiState: AppUiState,
    appActions: AppActions,
    contentPadding: PaddingValues,
    showDialog: (String) -> Unit,
) {
    ScreenContent(contentPadding = contentPadding) {
        SettingsGroup(
            title = "设备与网络",
            items = listOf(
                {
                    SettingRow(
                        iconRes = R.drawable.material_symbols_smartphone,
                        title = "设备名称",
                        subtitle = appUiState.appSettings.alias,
                        onClick = { showDialog("alias") },
                    )
                },
                {
                    SettingRow(
                        iconRes = R.drawable.material_symbols_router,
                        title = "网络端口",
                        subtitle = appUiState.appSettings.port.toString(),
                        onClick = { showDialog("port") },
                    )
                },
                {
                    SettingSwitch(
                        iconRes = R.drawable.material_symbols_download,
                        title = "允许接收文件",
                        subtitle = when {
                            appUiState.appSettings.isForegroundServiceEnabled -> "关闭接收时也会关闭前台服务"
                            appUiState.appSettings.shouldSaveAutomatically -> "收到文件后直接保存，无需逐次确认"
                            else -> "收到文件前仍需手动确认"
                        },
                        checked = appUiState.appSettings.isReceiveEnabled,
                        onChange = appActions::updateReceiveEnabled,
                    )
                },
            ),
        )
        ReceiveModeSettings(
            appUiState = appUiState,
            appActions = appActions,
        )
        SettingsGroup(
            title = "文件与传输",
            items = listOf(
                {
                    SettingRow(
                        iconRes = R.drawable.material_symbols_folder_open,
                        title = "保存位置",
                        subtitle = folderLabel(uri = appUiState.appSettings.saveTreeUri),
                        onClick = appActions::chooseSaveFolder,
                    )
                },
                {
                    SettingSwitch(
                        iconRes = R.drawable.material_symbols_smartphone,
                        title = "保持屏幕常亮",
                        subtitle = "应用打开时防止屏幕休眠",
                        checked = appUiState.appSettings.isKeepScreenOnEnabled,
                        onChange = appActions::updateKeepScreenOn,
                    )
                },
            ),
        )
        SettingsGroup(
            title = "关于",
            items = listOf(
                {
                    SettingRow(
                        iconRes = R.drawable.material_symbols_info,
                        title = "关于 NativeSend",
                        subtitle = "原生 Android · 兼容 LocalSend 协议",
                        onClick = { showDialog("about") },
                    )
                },
            ),
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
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
