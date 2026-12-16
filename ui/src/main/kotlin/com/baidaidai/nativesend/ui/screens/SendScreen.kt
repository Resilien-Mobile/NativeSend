package com.baidaidai.nativesend.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.ui.components.common.ActiveTransfers
import com.baidaidai.nativesend.ui.components.common.BrandMark
import com.baidaidai.nativesend.ui.components.common.PermissionCard
import com.baidaidai.nativesend.ui.components.common.RadarGraphic
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.SectionHeading
import com.baidaidai.nativesend.ui.components.common.StatusPill
import com.baidaidai.nativesend.ui.components.common.formatBytes
import com.baidaidai.nativesend.ui.components.sendScreen.PeerCard
import com.baidaidai.nativesend.ui.components.sendScreen.PickTile
import com.baidaidai.nativesend.ui.components.sendScreen.SelectedFileRow
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState

@Composable
fun SendScreen(
    appUiState: AppUiState,
    appActions: AppActions,
    showDialog: (String) -> Unit,
    selectPeer: (Peer) -> Unit,
) {
    ScreenContent {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space = 10.dp),
            ) {
                BrandMark(modifier = Modifier.size(size = 34.dp))
                Text(
                    text = "NativeSend",
                    style = MaterialTheme.typography.titleLarge,
                    letterSpacing = (-0.8).sp,
                )
            }
            StatusPill(
                online = appUiState.transferState.isRunning && appUiState.hasNetworkPermission,
                label = if (appUiState.transferState.isRunning) "本机在线" else "未连接",
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(space = 8.dp)) {
            Text(
                text = "好东西，\n即刻分享。",
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                text = "在身边的设备之间，轻松传送文件。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(space = 6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Smartphone,
                    contentDescription = null,
                    modifier = Modifier.size(size = 15.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = appUiState.appSettings.alias,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!appUiState.hasNetworkPermission) PermissionCard(appActions = appActions)
        Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {
            SectionHeading(
                number = "01",
                title = "选择分享内容",
                trailing = if (appUiState.selectedFiles.isEmpty()) null else "${appUiState.selectedFiles.size} 个项目",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(space = 12.dp)) {
                PickTile(
                    title = "文件",
                    subtitle = "任意格式",
                    icon = Icons.Outlined.FolderOpen,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = appActions::pickFiles,
                )
                PickTile(
                    title = "照片",
                    subtitle = "照片与视频",
                    icon = Icons.Outlined.PhotoLibrary,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = appActions::pickMedia,
                )
                PickTile(
                    title = "文字",
                    subtitle = "文字与链接",
                    icon = Icons.Outlined.TextFields,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = { showDialog("text") },
                )
            }
            AnimatedVisibility(visible = appUiState.selectedFiles.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(size = 24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(
                                start = 18.dp,
                                end = 8.dp,
                                top = 6.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "待发送 · ${formatBytes(bytes = appUiState.selectedFiles.sumOf { it.size })}",
                                modifier = Modifier.weight(weight = 1f),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            TextButton(onClick = appActions::clearSelection) { Text(text = "清空") }
                        }
                        appUiState.selectedFiles.forEach { sharedFile ->
                            SelectedFileRow(sharedFile = sharedFile) { appActions.removeFile(id = sharedFile.id) }
                        }
                        Spacer(modifier = Modifier.height(height = 8.dp))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {
            SectionHeading(
                number = "02",
                title = "选择附近设备",
                trailing = if (appUiState.transferState.peers.isNotEmpty()) {
                    "${appUiState.transferState.peers.size} 台设备"
                } else {
                    null
                },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "与接收设备连接同一 Wi-Fi",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(weight = 1f),
                )
                TextButton(
                    onClick = appActions::refresh,
                    enabled = !appUiState.isRefreshing && appUiState.hasNetworkPermission,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    if (appUiState.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(size = 16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(size = 18.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(width = 5.dp))
                    Text(text = if (appUiState.isRefreshing) "搜索中" else "刷新")
                }
            }
            if (appUiState.transferState.peers.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(size = 28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(all = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(space = 10.dp),
                    ) {
                        RadarGraphic(
                            modifier = Modifier.size(size = 120.dp),
                            active = appUiState.transferState.isRunning,
                        )
                        Text(
                            text = if (appUiState.isRefreshing) "正在寻找附近的设备…" else "等待附近设备出现",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "在另一台设备打开 LocalSend 或 NativeSend，\n保持连接同一个网络。",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(
                            onClick = { showDialog("connect") },
                            enabled = appUiState.hasNetworkPermission,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Link,
                                contentDescription = null,
                                modifier = Modifier.size(size = 18.dp),
                            )
                            Spacer(modifier = Modifier.width(width = 6.dp))
                            Text(text = "通过 IP 手动连接")
                        }
                    }
                }
            } else {
                appUiState.transferState.peers.forEach { peer ->
                    PeerCard(
                        peer = peer,
                        canSend = appUiState.selectedFiles.isNotEmpty(),
                    ) {
                        if (appUiState.selectedFiles.isNotEmpty()) selectPeer(peer) else showDialog("textHint")
                    }
                }
                if (appUiState.selectedFiles.isEmpty()) {
                    Text(
                        text = "先选择文件、照片或文字，再点击设备发送。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { showDialog("connect") }) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = null,
                        modifier = Modifier.size(size = 18.dp),
                    )
                    Spacer(modifier = Modifier.width(width = 6.dp))
                    Text(text = "手动连接其他设备")
                }
            }
        }
        ActiveTransfers(
            appUiState = appUiState,
            appActions = appActions,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                modifier = Modifier.size(size = 13.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "局域网直连 · 无需互联网",
                modifier = Modifier.padding(start = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
