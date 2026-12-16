package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState
import java.text.DateFormat
import java.util.Date

@Composable
fun ActiveTransfers(
    appUiState: AppUiState,
    appActions: AppActions,
) {
    val active = appUiState.transferState.transfers.filter {
        it.status == TransferStatus.Transferring ||
            it.status == TransferStatus.Waiting
    }
    if (active.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {
            SectionHeading(
                number = null,
                title = "正在传输",
                trailing = "${active.size} 个项目",
            )
            active.forEach {
                TransferCard(
                    transferRecord = it,
                    appActions = appActions,
                )
            }
        }
    }
}

@Composable
fun TransferCard(
    transferRecord: TransferRecord,
    appActions: AppActions,
) {
    val active = transferRecord.status == TransferStatus.Waiting || transferRecord.status == TransferStatus.Transferring
    val receivedUri = transferRecord.uri
    val locale = LocalConfiguration.current.locales[0]
    val color = when (transferRecord.status) {
        TransferStatus.Completed -> MaterialTheme.colorScheme.primary
        TransferStatus.Failed, TransferStatus.Rejected -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(size = 22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().then(
            other = if (transferRecord.status == TransferStatus.Completed &&
                receivedUri != null &&
                transferRecord.direction == Direction.Receive
            ) {
                Modifier.clickable {
                    appActions.openFile(
                        uri = receivedUri,
                        mimeType = transferRecord.mimeType,
                    )
                }
            } else {
                Modifier
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(all = 18.dp),
            verticalArrangement = Arrangement.spacedBy(space = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    icon = if (transferRecord.direction ==
                        Direction.Send
                    ) {
                        Icons.Outlined.ArrowUpward
                    } else {
                        Icons.Outlined.ArrowDownward
                    },
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(size = 42.dp),
                )
                Column(
                    modifier = Modifier.weight(weight = 1f).padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(space = 3.dp),
                ) {
                    Text(
                        text = transferRecord.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${if (transferRecord.direction == Direction.Send) "发给" else "来自"} ${transferRecord.peerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (active) {
                    IconButton(
                        onClick = { appActions.cancelTransfer(id = transferRecord.id) },
                        modifier = Modifier.size(size = 40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "取消传输",
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (transferRecord.status ==
                            TransferStatus.Completed
                        ) {
                            Icons.Outlined.CheckCircle
                        } else {
                            Icons.Outlined.ErrorOutline
                        },
                        contentDescription = null,
                        modifier = Modifier.size(size = 20.dp),
                        tint = color,
                    )
                }
            }
            if (active) {
                LinearProgressIndicator(
                    progress = { transferRecord.progress },
                    modifier = Modifier.fillMaxWidth().height(height = 5.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusLabel(transferRecord = transferRecord),
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                )
                Text(
                    text = if (active) {
                        "${formatBytes(
                            bytes = transferRecord.transferredBytes,
                        )} / ${formatBytes(bytes = transferRecord.totalBytes)}"
                    } else {
                        formatBytes(bytes = transferRecord.totalBytes)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!active) {
                Text(
                    text = DateFormat.getDateTimeInstance(
                        DateFormat.SHORT,
                        DateFormat.SHORT,
                        locale,
                    ).format(Date(transferRecord.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            transferRecord.error?.takeIf {
                transferRecord.status == TransferStatus.Failed || transferRecord.status == TransferStatus.Rejected
            }?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (transferRecord.status == TransferStatus.Completed && receivedUri != null &&
                transferRecord.direction == Direction.Receive
            ) {
                Text(
                    text = "点击打开文件",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

fun statusLabel(transferRecord: TransferRecord): String = when (transferRecord.status) {
    TransferStatus.Waiting -> if (transferRecord.direction == Direction.Receive) "等待你的确认" else "等待对方确认"
    TransferStatus.Transferring -> "传输中 · ${(transferRecord.progress * 100).toInt()}%"
    TransferStatus.Completed -> "传输完成"
    TransferStatus.Rejected -> "对方已拒绝"
    TransferStatus.Cancelled -> "已取消"
    TransferStatus.Failed -> "传输失败"
}
