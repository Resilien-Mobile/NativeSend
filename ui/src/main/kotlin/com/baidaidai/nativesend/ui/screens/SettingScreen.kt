package com.baidaidai.nativesend.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.components.common.BrandMark
import com.baidaidai.nativesend.ui.components.common.PageHeader
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.folderLabel
import com.baidaidai.nativesend.ui.components.common.settings.SettingDivider
import com.baidaidai.nativesend.ui.components.common.settings.SettingRow
import com.baidaidai.nativesend.ui.components.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.components.common.settings.SettingsGroup
import com.baidaidai.nativesend.ui.components.common.themeLabel
import com.baidaidai.nativesend.ui.components.receiveScreen.ReceiveModeSettings
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState

@Composable
internal fun SettingScreen(
    state: AppUiState,
    actions: AppActions,
    showDialog: (String) -> Unit,
    isExpanded: Boolean = false,
) {
    ScreenContent(isExpanded = isExpanded) {
        PageHeader(
            title = "设置",
            subtitle = "让 NativeSend 更适合你。",
            icon = Icons.Outlined.Settings,
        )
        SettingsGroup(title = "设备与网络") {
            SettingRow(
                icon = Icons.Outlined.Smartphone,
                title = "设备名称",
                subtitle = state.settings.alias,
                onClick = { showDialog("alias") },
            )
            SettingDivider()
            SettingRow(
                icon = Icons.Outlined.Router,
                title = "网络端口",
                subtitle = state.settings.port.toString(),
                onClick = { showDialog("port") },
            )
            SettingDivider()
            SettingSwitch(
                icon = Icons.Outlined.Download,
                title = "允许接收文件",
                subtitle = when {
                    state.settings.isForegroundServiceEnabled -> "关闭接收时也会关闭前台服务"
                    state.settings.shouldSaveAutomatically -> "收到文件后直接保存，无需逐次确认"
                    else -> "收到文件前仍需手动确认"
                },
                checked = state.settings.isReceiveEnabled,
                onChange = actions::updateReceiveEnabled,
            )
        }
        ReceiveModeSettings(
            state = state,
            actions = actions,
        )
        SettingsGroup(title = "外观") {
            SettingRow(
                icon = Icons.Outlined.DarkMode,
                title = "外观模式",
                subtitle = themeLabel(mode = state.settings.themeMode),
                onClick = { showDialog("theme") },
            )
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                SettingDivider()
                SettingSwitch(
                    icon = Icons.Outlined.Palette,
                    title = "使用壁纸配色",
                    subtitle = "跟随系统的动态色彩",
                    checked = state.settings.isDynamicColorEnabled,
                    onChange = actions::updateDynamicColors,
                )
            }
        }
        SettingsGroup(title = "文件与传输") {
            SettingRow(
                icon = Icons.Outlined.FolderOpen,
                title = "保存位置",
                subtitle = folderLabel(uri = state.settings.saveTreeUri),
                onClick = actions::chooseSaveFolder,
            )
            SettingDivider()
            SettingSwitch(
                icon = Icons.Outlined.Smartphone,
                title = "保持屏幕常亮",
                subtitle = "应用打开时防止屏幕休眠",
                checked = state.settings.isKeepScreenOnEnabled,
                onChange = actions::updateKeepScreenOn,
            )
        }
        SettingsGroup(title = "关于") {
            SettingRow(
                icon = Icons.Outlined.Info,
                title = "关于 NativeSend",
                subtitle = "原生 Android · 兼容 LocalSend 协议",
                onClick = { showDialog("about") },
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space = 8.dp),
        ) {
            BrandMark(modifier = Modifier.size(size = 30.dp))
            Text(
                text = "为身边的分享而生",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "NativeSend 1.0",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
