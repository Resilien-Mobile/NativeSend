package com.baidaidai.nativesend.ui.components.homeScreen

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.IconTile
import com.baidaidai.nativesend.ui.components.common.VerticalSpacer
import com.baidaidai.nativesend.ui.components.common.formatBytes

@Composable
fun PeerCard(
    peer: Peer,
    canSend: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = canSend,
        shape = RoundedCornerShape(size = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(all = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space = 14.dp),
        ) {
            IconTile(
                iconRes = if (peer.deviceType == "desktop" ||
                    peer.deviceType == "server"
                ) {
                    R.drawable.material_symbols_computer
                } else {
                    R.drawable.material_symbols_smartphone
                },
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(size = 52.dp),
            )
            Column(
                modifier = Modifier.weight(weight = 1f),
                verticalArrangement = Arrangement.spacedBy(space = 4.dp),
            ) {
                Text(
                    text = peer.alias,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = peer.deviceModel.ifBlank { peer.ip },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space = 4.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (peer.protocol == "https") {
                                R.drawable.material_symbols_lock
                            } else {
                                R.drawable.material_symbols_wifi
                            },
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(size = 11.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = if (peer.protocol == "https") "HTTPS 安全连接" else "HTTP 连接",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Icon(
                painter = painterResource(id = R.drawable.material_symbols_arrow_forward),
                contentDescription = if (canSend) "发送到 ${peer.alias}" else "先选择分享内容",
                modifier = Modifier.size(size = 22.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun PickTile(
    title: String,
    subtitle: String,
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(size = 24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = 12.dp,
                vertical = 22.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space = 7.dp),
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(size = 28.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            VerticalSpacer(height = 3.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun SelectedFileRow(
    sharedFile: SharedFile,
    remove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(
            start = 18.dp,
            end = 8.dp,
            top = 6.dp,
            bottom = 6.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space = 12.dp),
    ) {
        Icon(
            painter = painterResource(
                id = if (sharedFile.text != null) {
                    R.drawable.material_symbols_text_fields
                } else if (sharedFile.mimeType.startsWith(prefix = "image/")) {
                    R.drawable.material_symbols_photo_library
                } else {
                    R.drawable.material_symbols_insert_drive_file
                },
            ),
            contentDescription = null,
            modifier = Modifier.size(size = 22.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(weight = 1f)) {
            Text(
                text = sharedFile.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatBytes(bytes = sharedFile.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = remove,
            modifier = Modifier.size(size = 40.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.material_symbols_close),
                contentDescription = "移除 ${sharedFile.name}",
                modifier = Modifier.size(size = 18.dp),
            )
        }
    }
}
