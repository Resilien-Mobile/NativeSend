package com.baidaidai.nativesend.ui.components.homeScreen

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.TextInputDialog
import com.baidaidai.nativesend.ui.components.common.formatBytes
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel

/**
 * 按中控交互标记显示发送确认、文字输入或手动连接；领域错误由根布局统一展示。
 *
 * @param nativeSendHomeScreenViewModel 提供互斥输入弹窗标记、已选项目和目标设备，并处理确认、发送与清理动作。
 */
@Composable
fun HomeScreenDialogs(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
) {

    // 页面交互与发送数据
    val homeScreenUiState =
        nativeSendHomeScreenViewModel.homeScreenUiState
            .collectAsStateWithLifecycle()
            .value
    val selectedFiles =
        nativeSendHomeScreenViewModel.selectedFiles
            .collectAsStateWithLifecycle()
            .value
    val selectedSendPeer =
        nativeSendHomeScreenViewModel.selectedSendPeer
            .collectAsStateWithLifecycle()
            .value

    // 发送确认输入
    var sendPin by rememberSaveable(selectedSendPeer?.id) {

        mutableStateOf(value = "")

    }

    when {

        selectedSendPeer != null -> {

            AlertDialog(
                onDismissRequest = nativeSendHomeScreenViewModel::clearSelectedSendPeer,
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
                        if (selectedSendPeer.protocol == "http") {

                            Text(
                                text = "此设备使用 HTTP，传输内容不会加密。",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )

                        }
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
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                        )

                    }

                },
                confirmButton = {

                    Button(
                        onClick = {

                            nativeSendHomeScreenViewModel.sendSelectedFiles(
                                peer = selectedSendPeer,
                                pin = sendPin.ifBlank {

                                    null

                                },
                            )

                        },
                        enabled = selectedFiles.isNotEmpty(),
                    ) {

                        Text(text = "开始发送")

                    }

                },
                dismissButton = {

                    TextButton(onClick = nativeSendHomeScreenViewModel::clearSelectedSendPeer) {

                        Text(text = "取消")

                    }

                },
            )

        }

        homeScreenUiState.isTextDialogVisible -> {

            TextInputDialog(
                dialogTitle = "发送文字",
                inputLabel = "文字或链接",
                confirmButtonText = "添加",
                isMultilineInput = true,
                onDismiss = nativeSendHomeScreenViewModel::dismissDialog,
                onConfirm = { text ->

                    nativeSendHomeScreenViewModel.addCharacters(characters = text)
                    nativeSendHomeScreenViewModel.dismissDialog()

                },
            )

        }

        homeScreenUiState.isConnectDialogVisible -> {

            TextInputDialog(
                dialogTitle = "手动连接",
                inputLabel = "IP 地址或 IP:端口",
                confirmButtonText = "连接",
                supportingText = "例如 192.168.1.10:53317。设备需在同一局域网。",
                onDismiss = nativeSendHomeScreenViewModel::dismissDialog,
                onConfirm = { address ->

                    nativeSendHomeScreenViewModel.connectPeerByAddress(peerAddress = address)
                    nativeSendHomeScreenViewModel.dismissDialog()

                },
            )

        }

        else -> {

            Unit

        }

    }

}
