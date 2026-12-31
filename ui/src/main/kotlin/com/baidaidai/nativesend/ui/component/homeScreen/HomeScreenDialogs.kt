package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.component.common.ExpressiveDialog
import com.baidaidai.nativesend.ui.component.common.TextInputDialog
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog

/**
 * 根据中控操作展示文字输入、手动连接或核心重启确认弹窗。
 *
 * @param modifier 应用于当前显示的弹窗。
 * @param activeDialog 当前弹窗，无待处理操作时为 null。
 * @param onAddCharacters 用户确认添加文字时提交正文，由调用方在添加成功后关闭弹窗。
 * @param onConnectPeerByAddress 用户确认连接时提交地址，由调用方检查权限并关闭弹窗。
 * @param onRestartCore 用户确认强制重启时触发，由调用方关闭弹窗并执行重启。
 * @param onDismiss 用户取消操作时关闭当前弹窗。
 */
@Composable
fun HomeScreenDialogs(
    modifier: Modifier = Modifier,
    activeDialog: HomeScreenDialog?,
    onAddCharacters: (String) -> Unit,
    onConnectPeerByAddress: (String) -> Unit,
    onRestartCore: () -> Unit,
    onDismiss: () -> Unit,
) {

    when {

        activeDialog == HomeScreenDialog.Text -> {

            TextInputDialog(
                dialogTitle = "发送文字",
                placeholder = "文字或链接",
                confirmButtonText = "添加",
                isMultilineInput = true,
                onDismiss = onDismiss,
                onConfirm = onAddCharacters,
                modifier = modifier
            )

        }

        activeDialog == HomeScreenDialog.Connect -> {

            TextInputDialog(
                dialogTitle = "手动连接",
                placeholder = "IP 地址或 IP:端口",
                confirmButtonText = "连接",
                onDismiss = onDismiss,
                onConfirm = onConnectPeerByAddress,
                modifier = modifier
            )

        }

        activeDialog == HomeScreenDialog.RestartCore -> {

            ExpressiveDialog(
                onDismissRequest = onDismiss,
                title = { Text(text = "强制重启核心？") },
                content = {

                    Text(text = "重启会中断当前传输，并重新发现附近设备。已选择的待发送内容会保留。")

                },
                dismissButton = {

                    TextButton(onClick = onDismiss) {

                        Text(text = "取消")

                    }

                },
                confirmButton = {

                    Button(onClick = onRestartCore) {

                        Text(text = "强制重启")

                    }

                },
                modifier = modifier
            )

        }

    }

}

/** 预览强制重启核心前的操作确认。 */
@Preview
@Composable
private fun HomeScreenDialogsPreview() {

    MaterialTheme {

        HomeScreenDialogs(
            activeDialog = HomeScreenDialog.RestartCore,
            onAddCharacters = {},
            onConnectPeerByAddress = {},
            onRestartCore = {},
            onDismiss = {},
        )

    }

}
