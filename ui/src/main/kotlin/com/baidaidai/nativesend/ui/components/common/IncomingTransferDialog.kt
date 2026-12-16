package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.uistate.HomeScreenActions

@Composable
fun IncomingTransferDialog(
    incomingRequest: IncomingRequest,
    homeScreenActions: HomeScreenActions,
) {
    AlertDialog(
        onDismissRequest = {
            homeScreenActions.respondToRequest(
                id = incomingRequest.id,
                accept = false,
            )
        },
        icon = {
            Icon(
                painter = painterResource(id = R.drawable.material_symbols_download),
                contentDescription = null,
            )
        },
        title = { Text(text = "接收来自 ${incomingRequest.peer.alias} 的文件？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(space = 12.dp)) {
                Text(
                    text = "${incomingRequest.files.size} 个项目 · ${formatBytes(
                        bytes = incomingRequest.files.sumOf { sharedFile -> sharedFile.size },
                    )}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Column(
                    modifier = Modifier.heightIn(max = 220.dp)
                        .verticalScroll(state = rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(space = 8.dp),
                ) {
                    incomingRequest.files.forEach { sharedFile ->
                        Text(
                            text = sharedFile.name,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    text = "${incomingRequest.peer.ip} · 文件将在你确认后开始传输",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    homeScreenActions.respondToRequest(
                        id = incomingRequest.id,
                        accept = true,
                    )
                },
            ) {
                Text(text = "接收文件")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    homeScreenActions.respondToRequest(
                        id = incomingRequest.id,
                        accept = false,
                    )
                },
            ) {
                Text(text = "拒绝")
            }
        },
    )
}
