package com.baidaidai.nativesend.ui.component.settingScreen

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.component.common.settings.SettingsGroup

/**
 * 分别配置自动保存、持续监听、最近任务显示及完成通知，各开关独立同步。
 *
 * @param modifier 应用于接收与后台服务的设置分组。
 * @param appSettings 当前接收与通知偏好，关闭自动保存时前台通过底部面板确认，后台监听时通过通知确认。
 * @param isForegroundServiceRunning 前台服务的实际运行状态，用于区分启动中与已常驻的说明文案。
 * @param onAutoSaveChange 用户切换自动保存时提交新的接收策略。
 * @param onForegroundServiceChange 用户切换前台接收服务时请求启动或停止后台监听。
 * @param onHiddenFromRecentsChange 用户切换任务显示时提交最近任务卡片的隐藏偏好。
 * @param onReceiveNotificationsChange 用户切换接收完成通知时由调用方检查权限和保存偏好。
 */
@Composable
fun ReceiveModeSettings(
    modifier: Modifier = Modifier,
    appSettings: AppSettings,
    isForegroundServiceRunning: Boolean,
    onAutoSaveChange: (Boolean) -> Unit,
    onForegroundServiceChange: (Boolean) -> Unit,
    onHiddenFromRecentsChange: (Boolean) -> Unit,
    onReceiveNotificationsChange: (Boolean) -> Unit,
) {

    // 区分已请求启动与实际后台监听，避免过早显示服务已可用
    val foregroundServiceDescription = when {

        isForegroundServiceRunning -> "后台监听中"
        appSettings.isForegroundServiceEnabled -> "正在启动…"
        else -> "离开应用后仍可接收"

    }

    SettingsGroup(
        title = "接收与后台服务",
        items = listOf(
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_folder_open,
                    title = "自动保存文件",
                    subtitle = "无需确认即可接收，仅在可信网络中开启",
                    checked = appSettings.shouldSaveAutomatically,
                    onCheckedChange = onAutoSaveChange,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_router,
                    title = "前台接收服务",
                    subtitle = foregroundServiceDescription,
                    checked = appSettings.isForegroundServiceEnabled,
                    onCheckedChange = onForegroundServiceChange,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_smartphone,
                    title = "在最近任务中隐藏",
                    checked = appSettings.isHiddenFromRecents,
                    onCheckedChange = onHiddenFromRecentsChange,
                )

            },
            {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_notifications,
                    title = "接收完成通知",
                    checked = appSettings.isReceiveNotificationEnabled,
                    onCheckedChange = onReceiveNotificationsChange,
                )

            },
        ),
        modifier = modifier
    )

}

/** 预览保持后台监听且逐次确认接收的配置。 */
@Preview
@Composable
private fun ReceiveModeSettingsPreview() {

    MaterialTheme {

        Surface {

            ReceiveModeSettings(
                appSettings = AppSettings(
                    isForegroundServiceEnabled = true,
                    isReceiveNotificationEnabled = true,
                ),
                isForegroundServiceRunning = true,
                onAutoSaveChange = {},
                onForegroundServiceChange = {},
                onHiddenFromRecentsChange = {},
                onReceiveNotificationsChange = {},
            )

        }

    }

}
