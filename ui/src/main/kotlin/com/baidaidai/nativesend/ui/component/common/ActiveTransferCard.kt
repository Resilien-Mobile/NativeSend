package com.baidaidai.nativesend.ui.component.common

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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.theme.homeCardColor

/**
 * 展示一项传输的方向、对端、容量和进度，并提供中止该传输的操作。
 *
 * ```kotlin
 * ActiveTransferCard(transferRecord = transferRecord, onCancelTransfer = onCancelTransfer)
 * ```
 *
 * @param modifier 单个传输卡片的布局约束。
 * @param transferRecord 要展示的活动文件记录，提供方向、对端名称、总量与当前进度。
 * @param onCancelTransfer 用户点击取消按钮时接收该记录标识，并交传输层中止所属会话。
 */
@Composable
fun ActiveTransferCard(
    modifier: Modifier = Modifier,
    transferRecord: TransferRecord,
    onCancelTransfer: (transferRecordId: String) -> Unit,
) {

    val isSending = transferRecord.direction == Direction.Send
    val transferredSize = formatBytes(bytes = transferRecord.transferredBytes)
    val totalSize = formatBytes(bytes = transferRecord.totalBytes)

    Surface(
        shape = RoundedCornerShape(size = 22.dp),
        color = MaterialTheme.colorScheme.homeCardColor,
        modifier = modifier.fillMaxWidth()
    ) {

        Column(
            verticalArrangement = Arrangement.spacedBy(space = 12.dp),
            modifier = Modifier.padding(all = 18.dp)
        ) {

            // 方向、对端和取消操作都对应当前记录。
            Row(verticalAlignment = Alignment.CenterVertically) {

                IconTile(
                    iconRes = if (isSending) {

                        R.drawable.material_symbols_arrow_upward

                    } else {

                        R.drawable.material_symbols_arrow_downward

                    },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(size = 42.dp)
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(space = 3.dp),
                    modifier = Modifier
                        .weight(weight = 1f)
                        .padding(horizontal = 12.dp)
                ) {

                    Text(
                        text = transferRecord.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${if (isSending) "发给" else "来自"} ${transferRecord.peerName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                }
                IconButton(
                    onClick = {

                        onCancelTransfer(transferRecord.id)

                    },
                    modifier = Modifier.size(size = 40.dp)
                ) {

                    Icon(
                        painter = painterResource(id = R.drawable.material_symbols_close),
                        contentDescription = "取消传输",
                    )

                }

            }

            // 进度条和容量说明共用同一份传输快照。
            LinearProgressIndicator(
                progress = {

                    transferRecord.progress

                },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height = 5.dp)
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {

                Text(
                    text = transferStatusLabel(transferRecord = transferRecord),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "$transferredSize / $totalSize",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

            }

        }

    }

}

/** 预览传输中的文件进度与取消按钮。 */
@Preview(showBackground = true)
@Composable
private fun ActiveTransferCardPreview() {

    MaterialTheme {

        ActiveTransferCard(
            transferRecord = TransferRecord(
                id = "sending-file",
                fileName = "演示文稿.pdf",
                peerName = "我的电脑",
                direction = Direction.Send,
                totalBytes = 2_097_152,
                transferredBytes = 1_048_576,
                status = TransferStatus.Transferring,
            ),
            onCancelTransfer = {},
        )

    }

}
