package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.uistate.ReceivedCharacters

/**
 * 为前台已保存的完整文本提供复制、合法 URI 打开和关闭，队列中的下一条由关闭动作继续展示。
 *
 * ```kotlin
 * ReceivedCharactersDialog(
 *     receivedCharacters = receivedCharacters,
 *     onCopyReceivedCharacters = onCopy,
 *     onOpenReceivedUri = onOpen,
 *     onClearReceivedCharacters = onClose,
 * )
 * ```
 *
 * @param modifier 传给已收文本弹窗的布局参数。
 * @param receivedCharacters 已提交保存且完整读取的正文与来源；所有按钮绑定同一记录标识。
 * @param onCopyReceivedCharacters 点击复制时回传当前记录标识，调用方根据该标识复制原文。
 * @param onOpenReceivedUri 点击打开时回传当前记录标识，调用方负责验证链接并启动外部应用。
 * @param onClearReceivedCharacters 请求关闭时回传当前记录标识，调用方移除当前弹窗并推进接收队列。
 */
@Composable
fun ReceivedCharactersDialog(
    modifier: Modifier = Modifier,
    receivedCharacters: ReceivedCharacters,
    onCopyReceivedCharacters: (transferRecordId: String) -> Unit,
    onOpenReceivedUri: (transferRecordId: String) -> Unit,
    onClearReceivedCharacters: (transferRecordId: String) -> Unit,
) {

    // 每条接收正文保持独立的阅读位置
    val transferRecordId = receivedCharacters.transferRecordId
    val receivedCharactersScrollState = key(transferRecordId) {

        rememberScrollState()

    }

    val onClose = { onClearReceivedCharacters(transferRecordId) }

    ExpressiveDialog(
        onDismissRequest = onClose,
        title = {

            Text(text = "收到文本")

        },
        subtitle = {

            Text(
                text = "${receivedCharacters.fileName} · 来自 ${receivedCharacters.peerName}",
                style = MaterialTheme.typography.bodySmall,
            )

        },
        content = {

            Column {

                Text(
                    text = receivedCharacters.characters,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(state = receivedCharactersScrollState)
                )
                ReceivedCharactersActions(
                    characters = receivedCharacters.characters,
                    onCopyCharacters = {

                        onCopyReceivedCharacters(transferRecordId)

                    },
                    onOpenUri = {

                        onOpenReceivedUri(transferRecordId)

                    },
                )

            }

        },
        confirmButton = {

            Button(onClick = onClose) {

                Text(text = "关闭")

            }

        },
        modifier = modifier
    )

}

/** 预览已保存文本中的链接与来源信息。 */
@Preview(showBackground = true)
@Composable
private fun ReceivedCharactersDialogPreview() {

    MaterialTheme {

        ReceivedCharactersDialog(
            receivedCharacters = ReceivedCharacters(
                transferRecordId = "received-link",
                fileName = "链接.txt",
                peerName = "我的平板",
                characters = "https://example.com",
            ),
            onCopyReceivedCharacters = {},
            onOpenReceivedUri = {},
            onClearReceivedCharacters = {},
        )

    }

}
