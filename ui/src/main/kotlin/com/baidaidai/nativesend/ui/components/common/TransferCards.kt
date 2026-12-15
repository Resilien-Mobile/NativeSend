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
internal fun ActiveTransfers(
    state: AppUiState,
    actions: AppActions,
) {
    val active = state.transferState.transfers.filter {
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
                    record = it,
                    actions = actions,
                )
            }
        }
    }
}

@Composable
internal fun TransferCard(
    record: TransferRecord,
    actions: AppActions,
) {
    val active = record.status == TransferStatus.Waiting || record.status == TransferStatus.Transferring
    val receivedUri = record.uri
    val locale = LocalConfiguration.current.locales[0]
    val color = when (record.status) {
        TransferStatus.Completed -> MaterialTheme.colorScheme.primary
        TransferStatus.Failed, TransferStatus.Rejected -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(size = 22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().then(
            other = if (record.status == TransferStatus.Completed &&
                receivedUri != null &&
                record.direction == Direction.Receive
            ) {
                Modifier.clickable {
                    actions.openFile(
                        uri = receivedUri,
                        mimeType = record.mimeType,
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
                    icon = if (record.direction ==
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
                        text = record.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${if (record.direction == Direction.Send) "发给" else "来自"} ${record.peerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (active) {
                    IconButton(
                        onClick = { actions.cancelTransfer(id = record.id) },
                        modifier = Modifier.size(size = 40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "取消传输",
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (record.status ==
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
                    progress = { record.progress },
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
                    text = statusLabel(record = record),
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                )
                Text(
                    text = if (active) {
                        "${formatBytes(
                            bytes = record.transferredBytes,
                        )} / ${formatBytes(bytes = record.totalBytes)}"
                    } else {
                        formatBytes(bytes = record.totalBytes)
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
                    ).format(Date(record.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            record.error?.takeIf {
                record.status == TransferStatus.Failed || record.status == TransferStatus.Rejected
            }?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (record.status == TransferStatus.Completed && receivedUri != null &&
                record.direction == Direction.Receive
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

internal fun statusLabel(record: TransferRecord): String = when (record.status) {
    TransferStatus.Waiting -> if (record.direction == Direction.Receive) "等待你的确认" else "等待对方确认"
    TransferStatus.Transferring -> "传输中 · ${(record.progress * 100).toInt()}%"
    TransferStatus.Completed -> "传输完成"
    TransferStatus.Rejected -> "对方已拒绝"
    TransferStatus.Cancelled -> "已取消"
    TransferStatus.Failed -> "传输失败"
}
