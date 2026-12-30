package com.baidaidai.nativesend.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.ActiveTransferList
import com.baidaidai.nativesend.ui.components.common.HorizontalSpacer
import com.baidaidai.nativesend.ui.components.common.PermissionCard
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.SectionHeading
import com.baidaidai.nativesend.ui.components.common.VerticalSpacer
import com.baidaidai.nativesend.ui.components.common.formatBytes
import com.baidaidai.nativesend.ui.components.homeScreen.NearbyPeerCard
import com.baidaidai.nativesend.ui.components.homeScreen.ShareContentPickerTile
import com.baidaidai.nativesend.ui.components.homeScreen.SelectedFileRow
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog

/**
 * 组合分享内容、已选项目、附近设备和活动传输，页面自行消费布局传入的内容留白。
 *
 * @param nativeSendHomeScreenViewModel 中控独立数据流与用户动作的持有者，页面只观察并转交交互。
 * @param contentPadding 根布局提供的顶栏、安全区与悬浮底栏避让，由页面滚动容器自行消费。
 */
@Composable
fun HomeScreen(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    contentPadding: PaddingValues,
) {

    // 页面标志与独立数据流
    val homeScreenUiState by nativeSendHomeScreenViewModel.homeScreenUiState.collectAsStateWithLifecycle()
    val selectedFiles by nativeSendHomeScreenViewModel.selectedFiles.collectAsStateWithLifecycle()
    val transferState by nativeSendHomeScreenViewModel.transferState.collectAsStateWithLifecycle()

    // 可滚动的中控内容
    ScreenContent(contentPadding = contentPadding) {

        // 分享标题与授权提示
        Text(
            text = "即刻分享。",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
        )
        if (!homeScreenUiState.hasLocalNetworkPermission) {

            PermissionCard(homeScreenActions = nativeSendHomeScreenViewModel)

        }
        // 内容选择与待发送项目
        Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {

            SectionHeading(
                number = "01",
                title = "选择分享内容",
            )
            Row(horizontalArrangement = Arrangement.spacedBy(space = 12.dp)) {

                ShareContentPickerTile(
                    title = "文件",
                    subtitle = "任意格式",
                    iconRes = R.drawable.material_symbols_folder_open,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = nativeSendHomeScreenViewModel::pickFiles,
                )
                ShareContentPickerTile(
                    title = "照片",
                    subtitle = "照片与视频",
                    iconRes = R.drawable.material_symbols_photo_library,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = nativeSendHomeScreenViewModel::pickMedia,
                )
                ShareContentPickerTile(
                    title = "文字",
                    subtitle = "文字与链接",
                    iconRes = R.drawable.material_symbols_text_fields,
                    modifier = Modifier.weight(weight = 1f),
                    onClick = {

                        nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.Text)

                    },
                )

            }
            AnimatedVisibility(visible = selectedFiles.isNotEmpty()) {

                Surface(
                    shape = RoundedCornerShape(size = 24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {

                    Column {

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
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
                            TextButton(onClick = nativeSendHomeScreenViewModel::clearSelectedFiles) {

                                Text(text = "清空")

                            }

                        }
                        selectedFiles.forEach { sharedFile ->

                            SelectedFileRow(
                                sharedFile = sharedFile,
                                onRemoveSelectedFile = {

                                    nativeSendHomeScreenViewModel.removeSelectedFile(sharedFileId = sharedFile.id)

                                },
                            )

                        }
                        VerticalSpacer(height = 8.dp)

                    }

                }

            }

        }
        // 附近设备发现与手动连接
        Column(verticalArrangement = Arrangement.spacedBy(space = 14.dp)) {

            SectionHeading(
                number = "02",
                title = "选择附近设备",
                trailingContent = {

                    TextButton(
                        onClick = nativeSendHomeScreenViewModel::refreshNearbyPeers,
                        enabled = !homeScreenUiState.isRefreshing && homeScreenUiState.hasLocalNetworkPermission,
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

                },
            )
            if (transferState.peers.isEmpty()) {

                Text(
                    text = if (homeScreenUiState.isRefreshing) "正在寻找附近的设备…" else "等待附近设备出现",
                    modifier = Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

            } else {

                transferState.peers.forEach { peer ->

                    NearbyPeerCard(
                        peer = peer,
                        canSend = selectedFiles.isNotEmpty(),
                    ) {

                        nativeSendHomeScreenViewModel.selectSendPeer(peer = peer)

                    }

                }

            }
            TextButton(
                onClick = {

                    nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.Connect)

                },
                enabled = homeScreenUiState.hasLocalNetworkPermission,
            ) {

                Icon(
                    painter = painterResource(id = R.drawable.material_symbols_add),
                    contentDescription = null,
                    modifier = Modifier.size(size = 18.dp),
                )
                HorizontalSpacer(width = 6.dp)
                Text(text = "手动连接其他设备")

            }

        }
        // 活动传输与取消操作
        ActiveTransferList(
            transferState = transferState,
            homeScreenActions = nativeSendHomeScreenViewModel,
        )

    }

}
