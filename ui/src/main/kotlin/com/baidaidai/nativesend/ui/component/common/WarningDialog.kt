package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.ui.R

/**
 * 展示领域错误的标题与详情，只能通过确认按钮清除，防止无意忽略失败。
 *
 * ```kotlin
 * WarningDialog(error = fileError, onDismiss = onErrorConfirmed)
 * ```
 *
 * @param modifier 应用到错误确认弹窗容器的布局约束。
 * @param error 需要用户确认的领域错误，使用其标题和详情展示，不在组件内解析原始异常。
 * @param onDismiss 仅在用户点击“知道了”按钮时触发，调用方据此清空对应错误流；外部点击与返回不触发。
 */
@Composable
fun WarningDialog(
    modifier: Modifier = Modifier,
    error: NativeSendError,
    onDismiss: () -> Unit,
) {

    ExpressiveDialog(
        onDismissRequest = {},
        dialogProperties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        icon = {

            Icon(
                painter = painterResource(id = R.drawable.material_symbols_info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )

        },
        title = {

            Text(text = error.title)

        },
        content = {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(state = rememberScrollState())
            ) {

                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

            }

        },
        confirmButton = {

            Button(onClick = onDismiss) {

                Text(text = "知道了")

            }

        },
        modifier = modifier
    )

}

/** 预览需要用户确认的文件读取错误。 */
@Preview(showBackground = true)
@Composable
private fun WarningDialogPreview() {

    MaterialTheme {

        WarningDialog(
            error = FileError(message = "无法读取所选文件，请重新选择。"),
            onDismiss = {},
        )

    }

}
