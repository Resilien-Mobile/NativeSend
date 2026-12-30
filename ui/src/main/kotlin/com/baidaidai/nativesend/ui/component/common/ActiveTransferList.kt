package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState

/**
 * 从实时传输数据中筛选等待和传输中的记录，组合活动项目数量与进度卡片。
 *
 * ```kotlin
 * ActiveTransferList(transferState = transferState, onCancelTransfer = onCancelTransfer)
 * ```
 *
 * @param modifier 活动传输分区的布局约束，无活动记录时不占用空间。
 * @param transferState 实时传输数据，只将 Waiting 和 Transferring 记录作为活动项目展示。
 * @param onCancelTransfer 点击某张卡片的取消按钮时回传记录标识，由调用方中止所属会话。
 */
@Composable
fun ActiveTransferList(
    modifier: Modifier = Modifier,
    transferState: TransferState,
    onCancelTransfer: (transferRecordId: String) -> Unit,
) {

    val activeTransferRecords = transferState.transfers.filter { transferRecord ->

        transferRecord.status.isTransferActive()

    }
    if (activeTransferRecords.isEmpty()) return

    Column(
        verticalArrangement = Arrangement.spacedBy(space = 12.dp),
        modifier = modifier
    ) {

        SectionHeading(
            number = null,
            title = "正在传输",
        ) {

            Text(
                text = "${activeTransferRecords.size} 个项目",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

        }
        activeTransferRecords.forEach { transferRecord ->

            key(transferRecord.id) {

                ActiveTransferCard(
                    transferRecord = transferRecord,
                    onCancelTransfer = onCancelTransfer,
                )

            }

        }

    }

}

/** 预览等待确认的传输在列表中的展示。 */
@Preview(showBackground = true)
@Composable
private fun ActiveTransferListPreview() {

    MaterialTheme {

        ActiveTransferList(
            transferState = TransferState(
                transfers = listOf(
                    TransferRecord(
                        id = "waiting-file",
                        fileName = "照片.jpg",
                        peerName = "我的平板",
                        direction = Direction.Receive,
                        totalBytes = 2_097_152,
                    ),
                ),
            ),
            onCancelTransfer = {},
        )

    }

}
