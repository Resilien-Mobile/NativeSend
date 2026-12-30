package com.baidaidai.nativesend.ui.components.settingScreen

import androidx.compose.runtime.Composable
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.components.common.settings.SettingsGroup
import com.baidaidai.nativesend.ui.uistate.SettingScreenActions

/**
 * 分别配置自动保存、持续监听、最近任务显示及完成通知，各开关独立同步。
 *
 * @param appSettings 当前接收与通知偏好，自动保存关闭时前台弹窗确认、后台通知确认。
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
                    subtitle = "开启后直接保存；关闭时在弹窗或通知中选择接收、拒绝",
                    checked = appSettings.shouldSaveAutomatically,
                    onCheckedChange = settingScreenActions::updateAutoSave,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_router,
                    title = "前台接收服务",
                    subtitle = when {

                        isForegroundServiceRunning -> {

                            "常驻监听中，后台请求按自动保存设置处理"

                        }
                        appSettings.isForegroundServiceEnabled -> {

                            "正在启动后台监听，不改变自动保存设置"

                        }
                        else -> {

                            "离开应用后继续监听，支持通知接收或拒绝"

                        }

                    },
                    checked = appSettings.isForegroundServiceEnabled,
                    onCheckedChange = settingScreenActions::updateForegroundServiceEnabled,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_smartphone,
                    title = "隐藏后台任务",
                    subtitle = "在最近任务列表隐藏应用，可从桌面或服务通知返回",
                    checked = appSettings.isHiddenFromRecents,
                    onCheckedChange = settingScreenActions::updateHiddenFromRecents,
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
