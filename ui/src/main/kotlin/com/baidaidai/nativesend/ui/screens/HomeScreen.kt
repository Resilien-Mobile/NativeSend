package com.baidaidai.nativesend.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.ActiveTransfers
import com.baidaidai.nativesend.ui.components.common.HorizontalSpacer
import com.baidaidai.nativesend.ui.components.common.PermissionCard
import com.baidaidai.nativesend.ui.components.common.RadarGraphic
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.SectionHeading
import com.baidaidai.nativesend.ui.components.common.VerticalSpacer
import com.baidaidai.nativesend.ui.components.common.formatBytes
import com.baidaidai.nativesend.ui.components.homeScreen.PeerCard
import com.baidaidai.nativesend.ui.components.homeScreen.PickTile
import com.baidaidai.nativesend.ui.components.homeScreen.SelectedFileRow
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog

@Composable
fun HomeScreen(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    contentPadding: PaddingValues,
) {
    // 页面标志与独立数据流
    val homeScreenUiState by nativeSendHomeScreenViewModel.homeScreenUiState.collectAsStateWithLifecycle()
    val selectedFiles by nativeSendHomeScreenViewModel.selectedFiles.collectAsStateWithLifecycle()
    val transferState by nativeSendHomeScreenViewModel.transferState.collectAsStateWithLifecycle()
    val homeScreenPreferences by nativeSendHomeScreenViewModel.homeScreenPreferences.collectAsStateWithLifecycle()

    ScreenContent(contentPadding = contentPadding) {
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
                    painter = painterResource(id = R.drawable.material_symbols_smartphone),
                    contentDescription = null,
                    modifier = Modifier.size(size = 15.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = homeScreenPreferences.alias,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!homeScreenUiState.hasNetworkPermission) PermissionCard(homeScreenActions = nativeSendHomeScreenViewModel)
        Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {
            SectionHeading(
                number = "01",
                title = "选择分享内容",
                trailing = if (selectedFiles.isEmpty()) null else "${selectedFiles.size} 个项目",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(space = 12.dp)) {
                PickTile(
                    title = "文件",
                    subtitle = "任意格式",
                    iconRes = R.drawable.material_symbols_folder_open,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = nativeSendHomeScreenViewModel::pickFiles,
                )
                PickTile(
                    title = "照片",
                    subtitle = "照片与视频",
                    iconRes = R.drawable.material_symbols_photo_library,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = nativeSendHomeScreenViewModel::pickMedia,
                )
                PickTile(
                    title = "文字",
                    subtitle = "文字与链接",
                    iconRes = R.drawable.material_symbols_text_fields,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = { nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.Text) },
                )
            }
            AnimatedVisibility(visible = selectedFiles.isNotEmpty()) {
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
                                text = "待发送 · ${formatBytes(bytes = selectedFiles.sumOf { it.size })}",
                                modifier = Modifier.weight(weight = 1f),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            TextButton(onClick = nativeSendHomeScreenViewModel::clearSelection) { Text(text = "清空") }
                        }
                        selectedFiles.forEach { sharedFile ->
                            SelectedFileRow(sharedFile = sharedFile) { nativeSendHomeScreenViewModel.removeFile(id = sharedFile.id) }
                        }
                        VerticalSpacer(height = 8.dp)
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {
            SectionHeading(
                number = "02",
                title = "选择附近设备",
                trailing = if (transferState.peers.isNotEmpty()) {
                    "${transferState.peers.size} 台设备"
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
                    onClick = nativeSendHomeScreenViewModel::refresh,
                    enabled = !homeScreenUiState.isRefreshing && homeScreenUiState.hasNetworkPermission,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    if (homeScreenUiState.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(size = 16.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.material_symbols_refresh),
                            contentDescription = null,
                            modifier = Modifier.size(size = 18.dp),
                        )
                    }
                    HorizontalSpacer(width = 5.dp)
                    Text(text = if (homeScreenUiState.isRefreshing) "搜索中" else "刷新")
                }
            }
            if (transferState.peers.isEmpty()) {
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
                            active = transferState.isRunning,
                        )
                        Text(
                            text = if (homeScreenUiState.isRefreshing) "正在寻找附近的设备…" else "等待附近设备出现",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "在另一台设备打开 LocalSend 或 NativeSend，\n保持连接同一个网络。",
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        TextButton(
                            onClick = { nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.Connect) },
                            enabled = homeScreenUiState.hasNetworkPermission,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.material_symbols_link),
                                contentDescription = null,
                                modifier = Modifier.size(size = 18.dp),
                            )
                            HorizontalSpacer(width = 6.dp)
                            Text(text = "通过 IP 手动连接")
                        }
                    }
                }
            } else {
                transferState.peers.forEach { peer ->
                    PeerCard(
                        peer = peer,
                        canSend = selectedFiles.isNotEmpty(),
                    ) {
                        nativeSendHomeScreenViewModel.selectPeer(peer = peer)
                    }
                }
                if (selectedFiles.isEmpty()) {
                    Text(
                        text = "先选择文件、照片或文字，再点击设备发送。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.Connect) }) {
                    Icon(
                        painter = painterResource(id = R.drawable.material_symbols_add),
                        contentDescription = null,
                        modifier = Modifier.size(size = 18.dp),
                    )
                    HorizontalSpacer(width = 6.dp)
                    Text(text = "手动连接其他设备")
                }
            }
        }
        ActiveTransfers(
            transferState = transferState,
            homeScreenActions = nativeSendHomeScreenViewModel,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.material_symbols_lock),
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
