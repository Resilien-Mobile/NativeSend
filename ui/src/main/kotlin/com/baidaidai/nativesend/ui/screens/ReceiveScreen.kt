package com.baidaidai.nativesend.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.components.common.ActiveTransfers
import com.baidaidai.nativesend.ui.components.common.InfoCard
import com.baidaidai.nativesend.ui.components.common.PageHeader
import com.baidaidai.nativesend.ui.components.common.PermissionCard
import com.baidaidai.nativesend.ui.components.common.RadarGraphic
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.StatusPill
import com.baidaidai.nativesend.ui.components.common.folderLabel
import com.baidaidai.nativesend.ui.components.receiveScreen.ReceiveModeSettings
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState

@Composable
fun ReceiveScreen(
    appUiState: AppUiState,
    appActions: AppActions,
) {
    ScreenContent {
        PageHeader(
            title = "接收",
            subtitle = "让分享，来到你身边。",
            icon = Icons.Outlined.Download,
        )
        if (!appUiState.hasNetworkPermission) PermissionCard(appActions = appActions)
        val ready = appUiState.transferState.isRunning &&
            appUiState.appSettings.isReceiveEnabled &&
            appUiState.hasNetworkPermission
        val serviceStarting = appUiState.appSettings.isForegroundServiceEnabled && !appUiState.isForegroundServiceRunning
        val headline = when {
            !appUiState.appSettings.isReceiveEnabled -> "接收已暂停"
            serviceStarting -> "正在启动前台服务"
            ready && appUiState.isForegroundServiceRunning -> "服务器接收已开启"
            ready && appUiState.appSettings.shouldSaveAutomatically -> "自动保存已开启"
            ready -> "已准备好接收"
            else -> "正在等待网络"
        }
        val description = when {
            serviceStarting -> "服务启动后将持续在后台接收，\n收到文件后直接保存。"
            ready && appUiState.appSettings.shouldSaveAutomatically -> "在其他设备选择下面的名称，\n收到的文件会直接保存到指定位置。"
            ready -> "在其他设备选择下面的名称，\n收到请求后在此确认。"
            else -> "开启接收并连接局域网，\n即可接收身边设备发来的文件。"
        }
        Surface(
            shape = RoundedCornerShape(size = 32.dp),
            color = if (ready) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(all = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(space = 16.dp),
            ) {
                RadarGraphic(
                    modifier = Modifier.size(size = 156.dp),
                    active = ready,
                )
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = description,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Surface(
                    shape = RoundedCornerShape(size = 16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = 18.dp,
                            vertical = 12.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(space = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Smartphone,
                            contentDescription = null,
                            modifier = Modifier.size(size = 22.dp),
                        )
                        Text(
                            text = appUiState.appSettings.alias,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(size = 24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(all = 20.dp),
                verticalArrangement = Arrangement.spacedBy(space = 18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Router,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.padding(start = 14.dp).weight(weight = 1f)) {
                        Text(
                            text = "本机地址",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        SelectionContainer {
                            Text(
                                text = if (appUiState.transferState.localIp.isBlank()) {
                                    "暂无局域网连接"
                                } else {
                                    "${appUiState.transferState.localIp}:${appUiState.appSettings.port}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    StatusPill(
                        online = ready,
                        label = if (ready) "可发现" else "离线",
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.padding(start = 14.dp).weight(weight = 1f)) {
                        Text(
                            text = "文件保存位置",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = folderLabel(uri = appUiState.appSettings.saveTreeUri),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = appActions::chooseSaveFolder) { Text(text = "更改") }
                }
            }
        }
        ReceiveModeSettings(
            appUiState = appUiState,
            appActions = appActions,
        )
        ActiveTransfers(
            appUiState = appUiState,
            appActions = appActions,
        )
        when {
            appUiState.isForegroundServiceRunning -> InfoCard(
                icon = Icons.Outlined.Router,
                title = "前台服务运行中",
                text = "离开应用后仍会接收文件，并直接保存到${folderLabel(uri = appUiState.appSettings.saveTreeUri)}。可在通知中停止服务。",
            )
            appUiState.appSettings.isForegroundServiceEnabled -> InfoCard(
                icon = Icons.Outlined.Router,
                title = "正在准备后台接收",
                text = "服务启动后会显示常驻通知。收到文件后直接保存，无需打开应用确认。",
            )
            appUiState.appSettings.isAutoSaveEnabled -> InfoCard(
                icon = Icons.Outlined.FolderOpen,
                title = "文件自动保存",
                text = "收到文件后直接保存到指定位置，无需逐次确认。前台服务关闭时，请保持应用打开以接收文件。",
            )
            else -> InfoCard(
                icon = Icons.Outlined.Shield,
                title = "每次接收，由你决定",
                text = "对方只能在你确认后发送文件。开启自动保存可免去逐次确认；前台服务关闭时，请保持应用打开以接收。",
            )
        }
    }
}
