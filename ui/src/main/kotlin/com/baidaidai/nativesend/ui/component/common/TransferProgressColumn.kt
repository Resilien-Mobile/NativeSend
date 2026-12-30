package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.uistate.TransferSheetState
import kotlin.time.TimeSource

/**
 * 以居中的加载动画、状态标题和波形进度条展示当前收发批次。确认整批成功后在原位播放对勾动画。
 * 调用方负责筛选批次和控制面板收起时间，组件不持有传输状态。
 *
 * ```kotlin
 * TransferProgressColumn(
 *     transferSheetState = sendingSheet,
 *     transferRecords = sendingRecords,
 * )
 * ```
 *
 * @param modifier 应用于进度区域的外层布局。
 * @param transferSheetState 已开始或已完成的批次，包含对端、清单和最终完成时间。
 * @param transferRecords 仅该批次的逐文件记录，尚未建立会话时可为空。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TransferProgressColumn(
    modifier: Modifier = Modifier,
    transferSheetState: TransferSheetState,
    transferRecords: List<TransferRecord>,
) {

    // 发送成功后记录可能已被清理，完成状态以整批回执为准。
    val isReceiving = transferSheetState.direction == Direction.Receive
    val isCompleted = transferSheetState.completedAt != null
    val totalBytes = transferSheetState.totalBytes
    val fileCount = transferSheetState.sharedFiles.size
    val transferredBytes = transferRecords.sumOf { it.transferredBytes }
    val completedFileCount = transferRecords.count { it.status == TransferStatus.Completed }

    // 等待首个项目、确认或保存期间没有可量化的剩余工作，保留不定进度。
    val isWaitingForPeer = if (isReceiving) {

        transferredBytes == 0L && completedFileCount == 0

    } else {

        transferRecords.all { it.status == TransferStatus.Waiting }

    }
    val hasTransferredAllBytes = totalBytes > 0 && transferredBytes >= totalBytes
    val hasTransferredAllFiles = fileCount > 0 && completedFileCount >= fileCount
    val isFinalizing = hasTransferredAllBytes || hasTransferredAllFiles
    val progress = when {

        isWaitingForPeer || isFinalizing -> {

            null

        }
        totalBytes > 0 -> {

            transferredBytes.toDouble() / totalBytes

        }
        completedFileCount > 0 && fileCount > 0 -> {

            completedFileCount.toDouble() / fileCount

        }
        else -> {

            null

        }

    }

    // 对方确认或本机保存前，进度文案最多显示 99%。
    val transferLabel = if (isReceiving) "接收中" else "发送中"
    val status = when {

        isCompleted -> {

            if (isReceiving) "接收完成" else "发送完成"

        }
        !isReceiving && transferSheetState.sessionId == null -> {

            "正在连接设备"

        }
        isReceiving && isWaitingForPeer -> {

            "等待对方发送"

        }
        isReceiving && isFinalizing -> {

            "正在保存"

        }
        isWaitingForPeer || isFinalizing -> {

            "等待对方确认"

        }
        progress != null -> {

            val percentage = (progress * 100)
                .toInt()
                .coerceIn(
                    minimumValue = 0,
                    maximumValue = 99,
                )
            "$transferLabel · $percentage%"

        }
        else -> {

            transferLabel

        }

    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {

        // 加载与成功共用同一尺寸和配色，进度由下方进度条向辅助功能报告。
        if (isCompleted) {

            TransferSuccessCheck()

        } else {

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(size = 84.dp)
                    .background(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                    )
            ) {

                LoadingIndicator(
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.clearAndSetSemantics {}
                )

            }

        }

        VerticalSpacer(16.dp)
        Text(
            text = status,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = if (isCompleted) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
        )
        VerticalSpacer(8.dp)
        val peerAlias = transferSheetState.peer.alias
        val peerLabel = if (isReceiving) "来自 $peerAlias" else "发送到 $peerAlias"
        val batchSummary = if (isCompleted || isWaitingForPeer) {

            "$peerLabel · $fileCount 个项目 · ${formatBytes(bytes = totalBytes)}"

        } else {

            "$peerLabel · $fileCount 个项目"

        }
        Text(
            text = batchSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (isCompleted) return@Column

        // 只有读写中的批次展示可量化进度，等待确认时保留不定波形。
        VerticalSpacer(20.dp)
        if (progress == null) {

            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())

        } else {

            LinearWavyProgressIndicator(
                progress = { progress.toFloat() },
                modifier = Modifier.fillMaxWidth()
            )

        }
        if (!isWaitingForPeer) {

            VerticalSpacer(8.dp)
            val progressDetails = if (totalBytes > 0) {

                "${formatBytes(bytes = transferredBytes)} / ${formatBytes(bytes = totalBytes)}"

            } else {

                "$completedFileCount / $fileCount 项"

            }
            Text(
                text = progressDetails,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

        }

    }

}

/** 对比发送中的波形进度与接收成功后的居中对勾。 */
@PreviewLightDark
@Composable
private fun TransferProgressColumnPreview() {

    val sharedFile = SharedFile(
        name = "资料.pdf",
        size = 1_048_576,
    )
    val sendingSheet = TransferSheetState(
        direction = Direction.Send,
        peer = Peer(
            fingerprint = "preview",
            alias = "客厅电脑",
            ip = "192.168.1.10",
        ),
        sharedFiles = listOf(sharedFile),
        isTransferring = true,
        sessionId = "preview",
    )
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {

        Surface {

            Column(verticalArrangement = Arrangement.spacedBy(space = 24.dp)) {

                TransferProgressColumn(
                    transferSheetState = sendingSheet,
                    transferRecords = listOf(
                        TransferRecord(
                            id = "preview:1",
                            fileName = sharedFile.name,
                            peerName = sendingSheet.peer.alias,
                            direction = Direction.Send,
                            totalBytes = sharedFile.size,
                            transferredBytes = 655_360,
                            status = TransferStatus.Transferring,
                        ),
                    ),
                )
                TransferProgressColumn(
                    transferSheetState = sendingSheet.copy(
                        direction = Direction.Receive,
                        isTransferring = false,
                        completedAt = TimeSource.Monotonic.markNow(),
                    ),
                    transferRecords = emptyList(),
                )

            }

        }

    }

}
