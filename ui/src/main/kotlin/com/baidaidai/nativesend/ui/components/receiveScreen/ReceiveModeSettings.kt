package com.baidaidai.nativesend.ui.components.receiveScreen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Router
import androidx.compose.runtime.Composable
import com.baidaidai.nativesend.ui.components.common.settings.SettingDivider
import com.baidaidai.nativesend.ui.components.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.components.common.settings.SettingsGroup
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState

@Composable
fun ReceiveModeSettings(
    appUiState: AppUiState,
    appActions: AppActions,
) {
    SettingsGroup(title = "接收与后台服务") {
        SettingSwitch(
            icon = Icons.Outlined.FolderOpen,
            title = "自动保存文件",
            subtitle = if (appUiState.appSettings.isForegroundServiceEnabled) {
                "前台服务开启时自动保存始终启用"
            } else {
                "无需逐次确认，文件直接保存到指定位置"
            },
            checked = appUiState.appSettings.shouldSaveAutomatically,
            onChange = appActions::updateAutoSave,
            enabled = !appUiState.appSettings.isForegroundServiceEnabled,
        )
        SettingDivider()
        SettingSwitch(
            icon = Icons.Outlined.Router,
            title = "前台接收服务",
            subtitle = when {
                appUiState.isForegroundServiceRunning -> "常驻通知运行中，离开应用后仍自动保存文件"
                appUiState.appSettings.isForegroundServiceEnabled -> "正在启动前台服务，启动后直接保存收到的文件"
                else -> "显式开启后持续后台接收，并自动保存文件"
            },
            checked = appUiState.appSettings.isForegroundServiceEnabled,
            onChange = appActions::updateForegroundServiceEnabled,
        )
        SettingDivider()
        SettingSwitch(
            icon = Icons.Outlined.Notifications,
            title = "接收完成通知",
            subtitle = "每收到一个文件、图片或文本后通知我",
            checked = appUiState.appSettings.isReceiveNotificationEnabled,
            onChange = appActions::updateReceiveNotificationsEnabled,
        )
    }
}
