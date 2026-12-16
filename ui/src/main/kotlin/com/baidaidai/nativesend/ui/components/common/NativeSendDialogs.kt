package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Download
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState

@Composable
fun NativeSendDialogs(
    appUiState: AppUiState,
    appActions: AppActions,
    dialog: String?,
    onDialogChange: (String?) -> Unit,
    sendPeer: Peer?,
    onSendPeerChange: (Peer?) -> Unit,
) {
    appUiState.transferState.incoming?.let { request ->
        AlertDialog(
            onDismissRequest = {
                appActions.respondToRequest(
                    id = request.id,
                    accept = false,
                )
            },
            icon = {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = null,
                )
            },
            title = { Text(text = "接收来自 ${request.peer.alias} 的文件？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {
                    Text(
                        text = "${request.files.size} 个项目 · ${formatBytes(bytes = request.files.sumOf { it.size })}",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Column(
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(state = rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(space = 8.dp),
                    ) {
                        request.files.forEach {
                            Text(
                                text = it.name,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Text(
                        text = "${request.peer.ip} · 文件将在你确认后开始传输",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    appActions.respondToRequest(
                        id = request.id,
                        accept = true,
                    )
                }) { Text(text = "接收文件") }
            },
            dismissButton = {
                TextButton(onClick = {
                    appActions.respondToRequest(
                        id = request.id,
                        accept = false,
                    )
                }) { Text(text = "拒绝") }
            },
        )
    }
    sendPeer?.let { peer ->
        var pin by rememberSaveable(peer.id) { mutableStateOf(value = "") }
        AlertDialog(
            onDismissRequest = { onSendPeerChange(null) },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = null,
                )
            },
            title = { Text(text = "发送到 ${peer.alias}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(space = 16.dp)) {
                    Text(
                        text = "${appUiState.selectedFiles.size} 个项目 · ${formatBytes(
                            bytes = appUiState.selectedFiles.sumOf {
                                it.size
                            },
                        )}",
                    )
                    Text(
                        text = "${peer.ip}:${peer.port}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                    )
                    if (peer.protocol == "http") {
                        Text(
                            text = "此设备使用 HTTP，传输内容不会加密。",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter(predicate = Char::isDigit).take(n = 12) },
                        label = { Text(text = "接收端 PIN（可选）") },
                        supportingText = { Text(text = "仅在对方启用 PIN 验证时填写") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        appActions.send(
                            peer = peer,
                            pin = pin.ifBlank { null },
                        )
                        onSendPeerChange(null)
                    },
                    enabled = appUiState.selectedFiles.isNotEmpty(),
                ) { Text(text = "开始发送") }
            },
            dismissButton = { TextButton(onClick = { onSendPeerChange(null) }) { Text(text = "取消") } },
        )
    }
    when (dialog) {
        "text" -> TextInputDialog(
            title = "发送文字",
            label = "文字或链接",
            confirm = "添加",
            multiline = true,
            onDismiss = { onDialogChange(null) },
        ) { text ->
            appActions.addText(text = text)
            onDialogChange(null)
        }
        "connect" -> TextInputDialog(
            title = "手动连接",
            label = "IP 地址或 IP:端口",
            confirm = "连接",
            helper = "例如 192.168.1.10:53317。设备需在同一局域网。",
            onDismiss = { onDialogChange(null) },
        ) { address ->
            appActions.connect(address = address)
            onDialogChange(null)
        }
        "alias" -> TextInputDialog(
            title = "设备名称",
            label = "在附近设备中显示的名称",
            confirm = "保存",
            initial = appUiState.appSettings.alias,
            maxLength = 40,
            onDismiss = { onDialogChange(null) },
        ) { name ->
            appActions.updateAlias(alias = name)
            onDialogChange(null)
        }
        "port" -> TextInputDialog(
            title = "网络端口",
            label = "端口",
            confirm = "保存",
            initial = appUiState.appSettings.port.toString(),
            number = true,
            helper = "默认 53317。更改后会重新启动本机服务。",
            valid = { it.toIntOrNull() in 1024..65535 },
            onDismiss = { onDialogChange(null) },
        ) { port ->
            appActions.updatePort(port = port.toInt())
            onDialogChange(null)
        }
        "clearHistory" -> AlertDialog(
            onDismissRequest = { onDialogChange(null) },
            title = { Text(text = "清空传输记录？") },
            text = { Text(text = "已接收的文件会保留。正在进行的传输不会被取消。") },
            confirmButton = {
                TextButton(onClick = {
                    appActions.clearHistory()
                    onDialogChange(null)
                }) { Text(text = "清空记录") }
            },
            dismissButton = { TextButton(onClick = { onDialogChange(null) }) { Text(text = "取消") } },
        )
        "about" -> AlertDialog(
            onDismissRequest = { onDialogChange(null) },
            icon = { BrandMark(modifier = Modifier.size(size = 48.dp)) },
            title = { Text(text = "NativeSend") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {
                    Text(
                        text = "原生体验，自在传送。",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(text = "使用 Kotlin、Jetpack Compose 和 Material 3 构建，兼容 LocalSend v2 协议，在同一局域网中直接传输文件与文字。")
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
            confirmButton = { TextButton(onClick = { onDialogChange(null) }) { Text(text = "知道了") } },
        )
    }
}
