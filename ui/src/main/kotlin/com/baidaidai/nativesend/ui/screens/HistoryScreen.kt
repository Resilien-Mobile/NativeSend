package com.baidaidai.nativesend.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.components.common.EmptyState
import com.baidaidai.nativesend.ui.components.common.PageHeader
import com.baidaidai.nativesend.ui.components.common.ScreenContent
import com.baidaidai.nativesend.ui.components.common.TransferCard
import com.baidaidai.nativesend.ui.components.common.formatBytes
import com.baidaidai.nativesend.ui.components.historyScreen.StatCard
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppUiState

@Composable
internal fun HistoryScreen(
    state: AppUiState,
    actions: AppActions,
    clear: () -> Unit,
    isExpanded: Boolean = false,
) {
    ScreenContent(isExpanded = isExpanded) {
        var filter by rememberSaveable { mutableStateOf(value = "all") }
        Row(verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(weight = 1f)) {
                PageHeader(
                    title = "传输记录",
                    subtitle = "每一次分享，都在这里。",
                    icon = null,
                )
            }
            IconButton(
                onClick = clear,
                enabled = state.history.isNotEmpty(),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "清空记录",
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
            modifier = Modifier.horizontalScroll(state = rememberScrollState()),
        ) {
            listOf(
                "all" to "全部",
                "send" to "已发送",
                "receive" to "已接收",
            ).forEach { (
                key,
                label,
            ),
                ->
                FilterChip(
                    selected = filter == key,
                    onClick = { filter = key },
                    label = { Text(text = label) },
                    leadingIcon = if (filter == key) {
                        (
                            {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(size = 16.dp),
                                )
                            }
                            )
                    } else {
                        null
                    },
                )
            }
        }
        val records = state.history.filter {
            filter == "all" || (filter == "send" && it.direction == Direction.Send) ||
                (filter == "receive" && it.direction == Direction.Receive)
        }
        if (records.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.History,
                title = "还没有传输记录",
                text = "发送或接收第一份文件后，\n就能在这里找到它。",
            )
        } else {
            val completed = records.count { it.status == TransferStatus.Completed }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space = 12.dp),
            ) {
                StatCard(
                    value = "${records.size}",
                    label = "传输项目",
                    modifier = Modifier.weight(weight = 1f),
                )
                StatCard(
                    value = formatBytes(
                        bytes = records.filter {
                            it.status == TransferStatus.Completed
                        }.sumOf { it.totalBytes },
                    ),
                    label = "已完成 $completed 项",
                    modifier = Modifier.weight(weight = 1f),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {
                records.forEach { record ->
                    TransferCard(
                        record = record,
                        actions = actions,
                    )
                }
            }
        }
    }
}
