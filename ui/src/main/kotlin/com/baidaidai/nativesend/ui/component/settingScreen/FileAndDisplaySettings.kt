package com.baidaidai.nativesend.ui.component.settingScreen

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.settings.SettingRow
import com.baidaidai.nativesend.ui.component.common.settings.SettingSwitch
import com.baidaidai.nativesend.ui.component.common.settings.SettingsGroup

/**
 * 展示文件接收位置和显示偏好。
 *
 * @param modifier 应用于文件与显示分组。
 * @param receiveDirectory 当前保存位置的可读名称。
 * @param isKeepScreenOnEnabled 应用可见时是否阻止屏幕休眠。
 * @param onChooseReceiveDirectory 点击保存位置时请求打开系统目录选择器。
 * @param onKeepScreenOnChange 用户切换常亮开关时提交新的窗口偏好。
 */
@Composable
fun FileAndDisplaySettings(
    modifier: Modifier = Modifier,
    receiveDirectory: String,
    isKeepScreenOnEnabled: Boolean,
    onChooseReceiveDirectory: () -> Unit,
    onKeepScreenOnChange: (Boolean) -> Unit,
) {

    SettingsGroup(
        title = "文件与显示",
        items = buildList {

            add {

                SettingRow(
                    iconRes = R.drawable.material_symbols_folder_open,
                    title = "保存位置",
                    subtitle = receiveDirectory,
                    onClick = onChooseReceiveDirectory,
                )

            }
            add {

                SettingSwitch(
                    iconRes = R.drawable.material_symbols_smartphone,
                    title = "保持屏幕常亮",
                    checked = isKeepScreenOnEnabled,
                    onCheckedChange = onKeepScreenOnChange,
                )

            }

        },
        modifier = modifier
    )

}

/** 预览使用默认接收目录时的文件与显示设置。 */
@Preview(showBackground = true)
@Composable
private fun FileAndDisplaySettingsPreview() {

    MaterialTheme {

        FileAndDisplaySettings(
            receiveDirectory = "下载 / NativeSend",
            isKeepScreenOnEnabled = false,
            onChooseReceiveDirectory = {},
            onKeepScreenOnChange = {},
        )

    }

}
