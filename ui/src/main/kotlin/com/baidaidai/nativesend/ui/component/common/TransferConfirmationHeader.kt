package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.uistate.TransferSheetState

/**
 * 发送确认和接收审批共用的设备与清单摘要。调用方持有批次，标题供辅助功能区分收发方向。
 *
 * `TransferConfirmationHeader(transferSheetState = currentSheet)`
 *
 * @param modifier 应用于居中的摘要区域。
 * @param transferSheetState 当前待确认的批次，设备、方向和两枚徽章均来自同一份快照。
 */
@Composable
fun TransferConfirmationHeader(
    modifier: Modifier = Modifier,
    transferSheetState: TransferSheetState,
) {

    val peer = transferSheetState.peer
    val isReceiving = transferSheetState.direction == Direction.Receive
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {

        // 设备与后续进度动效占用相同空间，避免开始传输时图标跳动。
        Icon(
            painter = painterResource(id = resolvePeerIconResource(peer = peer)),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .size(size = 84.dp)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                )
                .padding(all = 22.dp)
        )
        VerticalSpacer(16.dp)
        Text(
            text = peer.alias,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {

                heading()
                contentDescription = if (isReceiving) "接收来自 ${peer.alias} 的内容？" else "发送到 ${peer.alias}"

            }
        )

        // 大字号或窄窗口下按整枚徽章换行，保持容量数值与单位在一起。
        VerticalSpacer(16.dp)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(
                space = 12.dp,
                alignment = Alignment.CenterHorizontally,
            ),
            verticalArrangement = Arrangement.spacedBy(space = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {

            val labelPadding = Modifier.padding(
                horizontal = 10.dp,
                vertical = 6.dp,
            )
            Badge(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {

                Text(
                    text = "${transferSheetState.sharedFiles.size} 个项目",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = labelPadding
                )

            }
            Badge(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ) {

                Text(
                    text = formatBytes(bytes = transferSheetState.totalBytes),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = labelPadding
                )

            }

        }

    }

}

/** 预览来自电脑的多文件接收摘要。 */
@PreviewLightDark
@Composable
private fun TransferConfirmationHeaderPreview() {

    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {

        Surface {

            TransferConfirmationHeader(
                transferSheetState = TransferSheetState(
                    direction = Direction.Receive,
                    peer = Peer(
                        fingerprint = "preview",
                        alias = "客厅电脑",
                        ip = "192.168.1.10",
                        deviceType = "desktop",
                    ),
                    sharedFiles = listOf(
                        SharedFile(
                            name = "资料.pdf",
                            size = 1_048_576,
                        ),
                        SharedFile(
                            name = "照片.jpg",
                            size = 2_097_152,
                        ),
                    ),
                ),
            )

        }

    }

}
