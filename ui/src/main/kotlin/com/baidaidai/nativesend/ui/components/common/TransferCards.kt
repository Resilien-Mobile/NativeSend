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

// 活动传输列表
/**
 * 从实时传输数据中筛选等待和传输中的记录，组合活动项目数量与进度卡片。
 *
 * @param transferState 实时传输数据，只将 Waiting 和 Transferring 记录作为活动项目展示。
 * @param homeScreenActions 供每张活动卡片请求中止对应传输的用户动作接口。
 */
@Composable
fun ActiveTransferList(
    transferState: TransferState,
    homeScreenActions: HomeScreenActions,
) {

    val activeTransferRecords = transferState.transfers.filter {

        it.status == TransferStatus.Transferring ||
            it.status == TransferStatus.Waiting

    }
    if (activeTransferRecords.isNotEmpty()) {

        Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {

            SectionHeading(
                number = null,
                title = "正在传输",
                trailingContent = {

                    Text(
                        text = "${activeTransferRecords.size} 个项目",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                },
            )
            activeTransferRecords.forEach {

                ActiveTransferCard(
                    transferRecord = it,
                    homeScreenActions = homeScreenActions,
                )

            }

        }

    }

}

// 单项传输进度
/**
 * 展示一项传输的方向、对端、容量和进度，并提供中止该传输的操作。
 *
 * @param transferRecord 要展示的活动文件记录，提供方向、对端名称、总量与当前进度。
 * @param homeScreenActions 用户点击取消按钮时接收该记录标识，并交传输层中止所属会话。
 */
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
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(size = 42.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(weight = 1f)
                        .padding(horizontal = 12.dp),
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
                    onClick = {

                        homeScreenActions.cancelTransfer(transferRecordId = transferRecord.id)

                    },
                    modifier = Modifier.size(size = 40.dp),
                ) {

                    Icon(
                        painter = painterResource(id = R.drawable.material_symbols_close),
                        contentDescription = "取消传输",
                    )

                }

            }
            LinearProgressIndicator(
                progress = {

                    transferRecord.progress

                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height = 5.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {

                Text(
                    text = transferStatusLabel(transferRecord = transferRecord),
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

// 传输状态文案
/**
 * 根据传输状态、方向与进度生成界面文案，区分等待自己或等待对方确认。
 *
 * @param transferRecord 包含当前状态、收发方向和进度的记录，用于区分等待谁确认与传输百分比。
 * @return 与当前方向、状态和传输进度对应的用户可见文案。
 */
fun transferStatusLabel(
    transferRecord: TransferRecord
): String = when (transferRecord.status) {

    TransferStatus.Waiting -> if (transferRecord.direction == Direction.Receive) "等待你的确认" else "等待对方确认"
    TransferStatus.Transferring -> "传输中 · ${(transferRecord.progress * 100).toInt()}%"
    TransferStatus.Completed -> "传输完成"
    TransferStatus.Rejected -> "对方已拒绝"
    TransferStatus.Cancelled -> "已取消"
    TransferStatus.Failed -> "传输失败"

}
