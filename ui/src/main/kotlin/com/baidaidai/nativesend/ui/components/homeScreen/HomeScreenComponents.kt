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

// 附近设备入口
/**
 * 展示附近设备名称、机型与连接协议，内容可发送时允许选择该对端。
 *
 * @param peer 用于显示名称、机型、地址和连接协议的已发现设备。
 * @param canSend 是否已有可发送内容；为 false 时卡片不可点并提示先选择内容。
 * @param onClick 卡片可发送且用户点击时触发，由调用方选择本次发送目标。
 */
@Composable
fun NearbyPeerCard(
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
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 18.dp),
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
                containerColor = MaterialTheme.colorScheme.primaryContainer,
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
                    text = peer.deviceModel.ifBlank {

                        peer.ip

                    },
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

// 分享内容入口
/**
 * 展示文件、照片或文字的内容选择入口，图标与文案由调用方提供。
 *
 * @param title 内容类型的主文案，例如文件、照片或文字。
 * @param subtitle 该入口支持的内容范围说明，显示为一行次级文案。
 * @param iconRes 代表内容类型的 drawable 资源 ID，仅作装饰，不重复朗读标题。
 * @param modifier 应用到整个可点击卡片的布局约束，调用方可据此设置等宽权重。
 * @param onClick 用户点击入口时触发，由调用方打开对应系统选择器或文字输入弹窗。
 */
@Composable
fun ShareContentPickerTile(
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

// 已选项目管理
/**
 * 展示已选内容的类型、名称和容量，通过 onRemoveSelectedFile 移除该项。
 *
 * @param sharedFile 已选择的分享项目，用于显示类型图标、名称和字节容量。
 * @param onRemoveSelectedFile 用户点击本行移除按钮时触发，由调用方移除该行对应的项目。
 */
@Composable
fun SelectedFileRow(
    sharedFile: SharedFile,
    onRemoveSelectedFile: () -> Unit,
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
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
            onClick = onRemoveSelectedFile,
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
