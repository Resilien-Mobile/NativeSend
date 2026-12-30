package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.ui.R
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.SharedFile

/**
 * 展示待接收清单、完整短文本预览及总大小；复制正文不替用户接受或拒绝。
 *
 * @param incomingRequest 当前待审批申请，包含申请标识、来源设备和需展示的文件清单。
 * @param modifier 作用于当前审批弹窗。
 * @param onRespondToRequest 仅在用户明确接收或拒绝时提交本批次的决定。
 * @param onCopyIncomingCharacters 点击复制时回传本批次和文字项目标识。
 */
@Composable
fun IncomingTransferDialog(
    modifier: Modifier = Modifier,
    incomingRequest: IncomingRequest,
    onRespondToRequest: (String, Boolean) -> Unit,
    onCopyIncomingCharacters: (String, String) -> Unit,
) {

    ExpressiveDialog(
        onDismissRequest = {},
        dialogProperties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
        icon = {

            Icon(
                painter = painterResource(id = R.drawable.material_symbols_download),
                contentDescription = null,
            )

        },
        title = {

            Text(text = "接收来自 ${incomingRequest.peer.alias} 的内容？")

        },
        content = {

            Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {

                Text(
                    text = "${incomingRequest.files.size} 个项目 · ${formatBytes(
                        bytes = incomingRequest.files.sumOf { sharedFile -> sharedFile.size },
                    )}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Column(
                    modifier = Modifier
                        .heightIn(max = 220.dp)
                        .verticalScroll(state = rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(space = 8.dp),
                ) {

                    incomingRequest.files.forEach { sharedFile ->

                        Text(
                            text = sharedFile.name,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        sharedFile.text?.let { characters ->

                            Text(
                                text = characters,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis,
                            )
                            ReceivedCharactersActions(
                                characters = characters,
                                onCopyCharacters = {

                                    onCopyIncomingCharacters(incomingRequest.id, sharedFile.id)

                                },
                            )

                        }

                    }

                }
                Text(
                    text = "${incomingRequest.peer.ip} · 确认接收后保存内容",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

            }

        },
        confirmButton = {

            Button(
                onClick = {

                    onRespondToRequest(incomingRequest.id, true)

                },
            ) {

                Text(text = "接收")

            }

        },
        dismissButton = {

            TextButton(
                onClick = {

                    onRespondToRequest(incomingRequest.id, false)

                },
            ) {

                Text(text = "拒绝")

            }

        },
        modifier = modifier
    )

}

/** 预览含可复制文本的接收申请。 */
@Preview(showBackground = true)
@Composable
private fun IncomingTransferDialogPreview() {

    MaterialTheme {

        IncomingTransferDialog(
            incomingRequest = IncomingRequest(
                id = "incoming",
                peer = Peer(
                    fingerprint = "tablet",
                    alias = "我的平板",
                    ip = "192.168.1.10",
                ),
                files = listOf(
                    SharedFile(
                        id = "incoming-text",
                        name = "文字.txt",
                        size = 9L,
                        mimeType = "text/plain",
                        text = "你好！",
                    ),
                ),
            ),
            onRespondToRequest = { _, _ -> },
            onCopyIncomingCharacters = { _, _ -> },
        )

    }

}
