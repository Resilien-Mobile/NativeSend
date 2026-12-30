package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.formatBytes

/**
 * @param modifier 应用于发送确认弹窗。
 * @param selectedSendPeer 用户点选的附近设备。
 * @param selectedFiles 本次待发送的清单。
 * @param onSend 确认后提交目标设备与可选 PIN。
 * @param onDismiss 用户取消时清除当前目标，保留已选文件。
 */
@Composable
fun SendConfirmationDialog(
    modifier: Modifier = Modifier,
    selectedSendPeer: Peer,
    selectedFiles: List<SharedFile>,
    onSend: (Peer, String?) -> Unit,
    onDismiss: () -> Unit,
) {

    var sendPin by remember(selectedSendPeer.id) {

        mutableStateOf(value = "")

    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {

            Icon(
                painter = painterResource(id = R.drawable.material_symbols_send),
                contentDescription = null,
            )

        },
        title = {

            Text(text = "发送到 ${selectedSendPeer.alias}")

        },
        text = {

            Column(verticalArrangement = Arrangement.spacedBy(space = 16.dp)) {

                Text(
                    text = "${selectedFiles.size} 个项目 · ${formatBytes(
                        bytes = selectedFiles.sumOf { sharedFile -> sharedFile.size },
                    )}",
                )
                Text(
                    text = "${selectedSendPeer.ip}:${selectedSendPeer.port}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
                Text(
                    text = "此设备使用 HTTP，传输内容不会加密。",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = sendPin,
                    onValueChange = { value ->

                        sendPin = value
                            .filter(predicate = Char::isDigit)
                            .take(n = 12)

                    },
                    label = {

                        Text(text = "接收端 PIN（可选）")

                    },
                    supportingText = {

                        Text(text = "仅在对方启用 PIN 验证时填写")

                    },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                )

            }

        },
        confirmButton = {

            Button(
                onClick = {

                    onSend(selectedSendPeer, sendPin.ifBlank { null })

                },
                enabled = selectedFiles.isNotEmpty(),
            ) {

                Text(text = "开始发送")

            }

        },
        dismissButton = {

            TextButton(onClick = onDismiss) {

                Text(text = "取消")

            }

        },
        modifier = modifier
    )

}

/** 预览即将发送的文件和目标设备。 */
@Preview
@Composable
private fun SendConfirmationDialogPreview() {

    MaterialTheme {

        SendConfirmationDialog(
            selectedSendPeer = Peer(
                fingerprint = "preview",
                alias = "客厅电脑",
                ip = "192.168.1.10",
            ),
            selectedFiles = listOf(
                SharedFile(
                    name = "资料.pdf",
                    size = 1_048_576,
                ),
            ),
            onSend = { _, _ -> },
            onDismiss = {},
        )

    }

}
