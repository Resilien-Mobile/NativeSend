package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.component.common.TextInputDialog
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog

/**
 * 根据中控操作展示文字输入或手动连接弹窗。
 *
 * @param modifier 应用于当前显示的弹窗。
 * @param activeDialog 当前输入弹窗，未请求输入时为 null。
 * @param onAddCharacters 用户确认添加文字时提交正文，由调用方在添加成功后关闭弹窗。
 * @param onConnectPeerByAddress 用户确认连接时提交地址，由调用方检查权限并关闭弹窗。
 * @param onDismiss 用户取消文字输入或手动连接时关闭对应弹窗。
 */
@Composable
fun HomeScreenDialogs(
    modifier: Modifier = Modifier,
    activeDialog: HomeScreenDialog?,
    onAddCharacters: (String) -> Unit,
    onConnectPeerByAddress: (String) -> Unit,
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

    }

}

/** 预览手动连接时的地址输入。 */
@Preview
@Composable
private fun HomeScreenDialogsPreview() {

    MaterialTheme {

        HomeScreenDialogs(
            activeDialog = HomeScreenDialog.Connect,
            onAddCharacters = {},
            onConnectPeerByAddress = {},
            onDismiss = {},
        )

    }

}
