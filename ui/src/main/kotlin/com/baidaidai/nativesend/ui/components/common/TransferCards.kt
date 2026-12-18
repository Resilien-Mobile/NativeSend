package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.uistate.HomeScreenActions

@Composable
fun ActiveTransfers(
    transferState: TransferState,
    homeScreenActions: HomeScreenActions,
) {
    val active = transferState.transfers.filter {
        it.status == TransferStatus.Transferring ||
            it.status == TransferStatus.Waiting
    }
    if (active.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {
            SectionHeading(
                number = null,
                title = "正在传输",
                trailingContent = {
                    Text(
                        text = "${active.size} 个项目",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            active.forEach {
                ActiveTransferCard(
                    transferRecord = it,
                    homeScreenActions = homeScreenActions,
                )
            }
        }
    }
}

@Composable
fun ActiveTransferCard(
    transferRecord: TransferRecord,
    homeScreenActions: HomeScreenActions,
) {
    Surface(
        shape = RoundedCornerShape(size = 22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(all = 18.dp),
            verticalArrangement = Arrangement.spacedBy(space = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(
                    iconRes = if (transferRecord.direction ==
                        Direction.Send
                    ) {
                        R.drawable.material_symbols_arrow_upward
                    } else {
                        R.drawable.material_symbols_arrow_downward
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
                IconButton(
                    onClick = { homeScreenActions.cancelTransfer(id = transferRecord.id) },
                    modifier = Modifier.size(size = 40.dp),
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.material_symbols_close),
                        contentDescription = "取消传输",
                    )
                }
            }
            LinearProgressIndicator(
                progress = { transferRecord.progress },
                modifier = Modifier.fillMaxWidth().height(height = 5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusLabel(transferRecord = transferRecord),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${formatBytes(
                        bytes = transferRecord.transferredBytes,
                    )} / ${formatBytes(bytes = transferRecord.totalBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
