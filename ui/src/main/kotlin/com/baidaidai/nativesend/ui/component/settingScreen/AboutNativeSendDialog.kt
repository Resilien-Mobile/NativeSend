package com.baidaidai.nativesend.ui.component.settingScreen

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.component.common.BrandMark
import com.baidaidai.nativesend.ui.component.common.ExpressiveDialog

/**
 * 展示当前版本支持的传输协议。
 *
 * @param modifier 应用于应用信息弹窗。
 * @param onDismiss 用户确认、返回或点击弹窗外部时请求关闭弹窗。
 */
@Composable
fun AboutNativeSendDialog(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
) {

    ExpressiveDialog(
        onDismissRequest = onDismiss,
        icon = {

            BrandMark(modifier = Modifier.size(size = 48.dp))

        },
        title = {

            Text(text = "NativeSend")

        },
        content = {

            Text(text = "LocalSend v2 · 仅支持 HTTP")

        },
        confirmButton = {

            TextButton(onClick = onDismiss) {

                Text(text = "知道了")

            }

        },
        modifier = modifier
    )

}

/** 预览协议说明。 */
@Preview
@Composable
private fun AboutNativeSendDialogPreview() {

    MaterialTheme {

        AboutNativeSendDialog(onDismiss = {})

    }

}
