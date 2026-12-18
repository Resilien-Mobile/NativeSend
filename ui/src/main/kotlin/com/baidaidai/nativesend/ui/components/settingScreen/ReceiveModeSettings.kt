package com.baidaidai.nativesend.ui.components.settingScreen

import androidx.compose.runtime.Composable
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.components.common.settings.SettingsGroup
import com.baidaidai.nativesend.ui.uistate.SettingScreenActions

/**
 * 组合自动保存、前台接收与接收通知设置，并根据当前接收模式控制开关可用性。
 *
 * @param appSettings 当前接收与通知偏好；前台服务启用时自动保存项固定开启且不可操作。
 * @param isForegroundServiceRunning 前台服务的实际运行状态，用于区分启动中与已常驻的说明文案。
 * @param settingScreenActions 接收开关变更并执行权限或持久化流程的设置动作接口。
 */
@Composable
fun ReceiveModeSettings(
    appSettings: AppSettings,
    isForegroundServiceRunning: Boolean,
    settingScreenActions: SettingScreenActions,
) {

    SettingsGroup(
        title = "接收与后台服务",
        items = listOf(
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_folder_open,
                    title = "自动保存文件",
                    subtitle = if (appSettings.isForegroundServiceEnabled) {

                        "前台服务开启时自动保存始终启用"

                    } else {

                        "无需逐次确认，文件直接保存到指定位置"

                    },
                    checked = appSettings.shouldSaveAutomatically,
                    onCheckedChange = settingScreenActions::updateAutoSave,
                    enabled = !appSettings.isForegroundServiceEnabled,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_router,
                    title = "前台接收服务",
                    subtitle = when {

                        isForegroundServiceRunning -> "常驻通知运行中，离开应用后仍自动保存文件"
                        appSettings.isForegroundServiceEnabled -> "正在启动前台服务，启动后直接保存收到的文件"
                        else -> "显式开启后持续后台接收，并自动保存文件"

                    },
                    checked = appSettings.isForegroundServiceEnabled,
                    onCheckedChange = settingScreenActions::updateForegroundServiceEnabled,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_notifications,
                    title = "接收完成通知",
                    subtitle = "每收到一个文件、图片或文本后通知我",
                    checked = appSettings.isReceiveNotificationEnabled,
                    onCheckedChange = settingScreenActions::updateReceiveNotificationsEnabled,
                )

            },
        ),
    )

}
