package com.baidaidai.nativesend.ui.components.common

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
import com.baidaidai.nativesend.ui.uistate.HomeScreenActions

/**
 * 展示待接收清单、完整短文本预览及总大小；复制正文不替用户接受或拒绝。
 *
 * @param incomingRequest 当前待审批申请，包含申请标识、来源设备和需展示的文件清单。
 * @param homeScreenActions 接收用户审批动作；接收传 true，拒绝传 false，不通过外部点击或返回默认作出选择。
 */
@Composable
fun IncomingTransferDialog(
    incomingRequest: IncomingRequest,
    homeScreenActions: HomeScreenActions,
) {

    ExpressiveDialog(
        onDismissRequest = {

        },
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

                                    homeScreenActions.copyIncomingCharacters(
                                        incomingRequestId = incomingRequest.id,
                                        sharedFileId = sharedFile.id,
                                    )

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

                    homeScreenActions.respondToRequest(
                        incomingRequestId = incomingRequest.id,
                        isAccepted = true,
                    )

                },
            ) {

                Text(text = "接收")

            }

        },
        dismissButton = {

            TextButton(
                onClick = {

                    homeScreenActions.respondToRequest(
                        incomingRequestId = incomingRequest.id,
                        isAccepted = false,
                    )

                },
            ) {

                Text(text = "拒绝")

            }

        },
    )

}
