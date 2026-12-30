package com.baidaidai.nativesend.ui.component.settingScreen

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT
import com.baidaidai.nativesend.domain.setting.model.MAX_DEVICE_ALIAS_LENGTH
import com.baidaidai.nativesend.domain.setting.model.validListenPorts
import com.baidaidai.nativesend.ui.component.common.TextInputDialog
import com.baidaidai.nativesend.ui.uistate.SettingScreenDialog

/**
 * 按设置页当前操作显示名称编辑、端口编辑或应用信息弹窗。
 *
 * @param modifier 应用于当前显示的弹窗。
 * @param activeDialog 当前请求的弹窗，为 null 时不显示任何弹窗。
 * @param appSettings 已保存的偏好，仅在打开编辑弹窗时用于初始化输入。
 * @param onUpdateAlias 用户确认保存后提交去除首尾空白的设备名称。
 * @param onUpdatePort 用户确认保存后提交有效范围内的监听端口。
 * @param onDismiss 提交修改、取消编辑或关闭应用信息时请求退出当前弹窗。
 */
@Composable
fun SettingScreenDialogs(
    modifier: Modifier = Modifier,
    activeDialog: SettingScreenDialog?,
    appSettings: AppSettings,
    onUpdateAlias: (String) -> Unit,
    onUpdatePort: (Int) -> Unit,
    onDismiss: () -> Unit,
) {

    if (activeDialog == null) return
    when (activeDialog) {

        SettingScreenDialog.Alias -> {

            TextInputDialog(
                dialogTitle = "设备名称",
                placeholder = "在附近设备中显示的名称",
                confirmButtonText = "保存",
                initialInput = appSettings.alias,
                maxInputLength = MAX_DEVICE_ALIAS_LENGTH,
                onDismiss = onDismiss,
                onConfirm = { alias ->

                    onUpdateAlias(alias)
                    onDismiss()

                },
                modifier = modifier
            )

        }

        SettingScreenDialog.Port -> {

            TextInputDialog(
                dialogTitle = "网络端口",
                placeholder = "端口（默认 $DEFAULT_LISTEN_PORT）",
                confirmButtonText = "保存",
                initialInput = appSettings.port.toString(),
                isNumericInput = true,
                isInputValid = { port ->

                    port.toIntOrNull() in validListenPorts

                },
                onDismiss = onDismiss,
                onConfirm = { port ->

                    onUpdatePort(port.toInt())
                    onDismiss()

                },
                modifier = modifier
            )

        }

        SettingScreenDialog.About -> {

            AboutNativeSendDialog(
                onDismiss = onDismiss,
                modifier = modifier
            )

        }

    }

}

/** 预览以当前监听端口为初始值的编辑弹窗。 */
@Preview
@Composable
private fun SettingScreenDialogsPreview() {

    MaterialTheme {

        SettingScreenDialogs(
            activeDialog = SettingScreenDialog.Port,
            appSettings = AppSettings(),
            onUpdateAlias = {},
            onUpdatePort = {},
            onDismiss = {},
        )

    }

}
