package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.IconTile
import com.baidaidai.nativesend.ui.component.common.resolvePeerIconResource
import com.baidaidai.nativesend.ui.theme.homeCardColor

/**
 * 展示附近设备的名称和机型，供用户选择发送目标。
 *
 * @param modifier 应用于可点击的设备卡片。
 * @param peer 已发现的设备，未提供机型时显示其局域网地址。
 * @param canSend 是否已有可发送内容，未选择内容时禁用卡片。
 * @param onClick 用户点击可用卡片时请求向该设备发送内容。
 */
@Composable
fun NearbyPeerCard(
    modifier: Modifier = Modifier,
    peer: Peer,
    canSend: Boolean,
    onClick: () -> Unit,
) {

    Surface(
        onClick = onClick,
        enabled = canSend,
        shape = RoundedCornerShape(size = 24.dp),
        color = MaterialTheme.colorScheme.homeCardColor,
        modifier = modifier
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(all = 18.dp)
        ) {

            IconTile(
                iconRes = resolvePeerIconResource(peer = peer),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(size = 52.dp)
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(space = 4.dp),
                modifier = Modifier.weight(weight = 1f)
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

            }
            Icon(
                painter = painterResource(id = R.drawable.material_symbols_arrow_forward),
                contentDescription = if (canSend) "发送到 ${peer.alias}" else "先选择分享内容",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size = 22.dp)
            )

        }

    }

}

/** 预览已选择分享内容时的附近设备。 */
@Preview
@Composable
private fun NearbyPeerCardPreview() {

    MaterialTheme {

        NearbyPeerCard(
            peer = Peer(
                fingerprint = "preview",
                alias = "客厅电脑",
                ip = "192.168.1.10",
                deviceModel = "Windows",
                deviceType = "desktop",
            ),
            canSend = true,
            onClick = {},
        )

    }

}
