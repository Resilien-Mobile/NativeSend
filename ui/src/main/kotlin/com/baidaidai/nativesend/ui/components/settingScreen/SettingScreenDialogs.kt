package com.baidaidai.nativesend.ui.components.settingScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.ui.components.common.BrandMark
import com.baidaidai.nativesend.ui.components.common.TextInputDialog
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel

/**
 * 显示设备名称、端口和应用信息弹窗，将确认后的值交给设置 ViewModel 校验与保存。
 *
 * @param nativeSendSettingScreenViewModel 提供当前名称、端口及弹窗标记，接收用户确认后的值并负责校验与保存。
 */
@Composable
fun SettingScreenDialogs(
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
) {

    // 页面交互与持久化偏好
    val settingScreenUiState =
        nativeSendSettingScreenViewModel.settingScreenUiState
            .collectAsStateWithLifecycle()
            .value
    val settingScreenPreferences =
        nativeSendSettingScreenViewModel.settingScreenPreferences
            .collectAsStateWithLifecycle()
            .value

    when {

        settingScreenUiState.isAliasDialogVisible -> TextInputDialog(
            dialogTitle = "设备名称",
            inputLabel = "在附近设备中显示的名称",
            confirmButtonText = "保存",
            initialInput = settingScreenPreferences.alias,
            maxInputLength = 40,
            onDismiss = nativeSendSettingScreenViewModel::dismissDialog,
            onConfirm = { alias ->

                nativeSendSettingScreenViewModel.updateAlias(alias = alias)
                nativeSendSettingScreenViewModel.dismissDialog()

            },
        )
        settingScreenUiState.isPortDialogVisible -> TextInputDialog(
            dialogTitle = "网络端口",
            inputLabel = "端口",
            confirmButtonText = "保存",
            initialInput = settingScreenPreferences.port.toString(),
            isNumericInput = true,
            supportingText = "默认 53317。更改后会重新启动本机服务。",
            isInputValid = { port ->

                port.toIntOrNull() in 1024..65535

            },
            onDismiss = nativeSendSettingScreenViewModel::dismissDialog,
            onConfirm = { port ->

                nativeSendSettingScreenViewModel.updatePort(port = port.toInt())
                nativeSendSettingScreenViewModel.dismissDialog()

            },
        )
        settingScreenUiState.isAboutDialogVisible -> AlertDialog(
            onDismissRequest = nativeSendSettingScreenViewModel::dismissDialog,
            icon = {

                BrandMark(modifier = Modifier.size(size = 48.dp))

            },
            title = {

                Text(text = "NativeSend")

            },
            text = {

                Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {

                    Text(
                        text = "原生体验，自在传送。",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "使用 Kotlin、Jetpack Compose 和 Material 3 构建，兼容 LocalSend v2 协议，在同一局域网中直接传输文件与文字。",
                    )
                    Text(
                        text = "无需账号或云端。HTTPS 连接使用设备证书保护传输。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "独立原生实现 · v1.0",
                        style = MaterialTheme.typography.labelMedium,
                    )

                }

            },
            confirmButton = {

                TextButton(onClick = nativeSendSettingScreenViewModel::dismissDialog) {

                    Text(text = "知道了")

                }

            },
        )
        else -> Unit

    }

}
