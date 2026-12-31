package com.baidaidai.nativesend.ui.component.settingScreen

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.settings.SettingRow
import com.baidaidai.nativesend.ui.component.common.settings.SettingsGroup

/**
 * 在设置页末尾提供日志排查和应用信息入口。
 *
 * @param modifier 应用于关于分组。
 * @param onShowDiagnosticLog 点击运行日志时进入诊断页面。
 * @param onShowAbout 点击关于入口时请求显示应用信息弹窗。
 */
@Composable
fun SettingScreenFooter(
    modifier: Modifier = Modifier,
    onShowDiagnosticLog: () -> Unit,
    onShowAbout: () -> Unit,
) {

    SettingsGroup(
        title = "关于",
        items = listOf(
            {

                SettingRow(
                    iconRes = R.drawable.material_symbols_insert_drive_file,
                    title = "运行日志",
                    subtitle = "本次运行的最近 500 条记录",
                    onClick = onShowDiagnosticLog,
                )

            },
            {

                SettingRow(
                    iconRes = R.drawable.material_symbols_info,
                    title = "NativeSend",
                    subtitle = "1.0",
                    onClick = onShowAbout,
                )

            },
        ),
        modifier = modifier
    )

}

/** 预览带版本号的关于入口。 */
@Preview(showBackground = true)
@Composable
private fun SettingScreenFooterPreview() {

    MaterialTheme {

        SettingScreenFooter(
            onShowDiagnosticLog = {},
            onShowAbout = {},
        )

    }

}
