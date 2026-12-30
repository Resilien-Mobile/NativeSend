package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.HorizontalSpacer
import com.baidaidai.nativesend.ui.component.common.SectionHeading

/**
 * 展示可选设备，在尚未发现设备时提示用户等待或手动连接。
 *
 * @param modifier 应用于设备分区。
 * @param peers 发现流程维护的设备列表，按调用方提供的顺序显示。
 * @param canSend 是否已有可向附近设备发送的内容。
 * @param hasLocalNetworkPermission 当前局域网权限，未授权时禁用刷新与手动连接。
 * @param isRefreshing 是否正在搜索设备，搜索期间显示进度并阻止重复刷新。
 * @param onRefreshNearbyPeers 用户点击刷新时请求搜索附近设备。
 * @param onSelectSendPeer 用户点击可发送的设备时回传目标设备。
 * @param onRequestManualConnection 用户点击手动连接时请求设备地址输入弹窗。
 */
@Composable
fun NearbyPeersSection(
    modifier: Modifier = Modifier,
    peers: List<Peer>,
    canSend: Boolean,
    hasLocalNetworkPermission: Boolean,
    isRefreshing: Boolean,
    onRefreshNearbyPeers: () -> Unit,
    onSelectSendPeer: (Peer) -> Unit,
    onRequestManualConnection: () -> Unit,
) {

    Column(
        verticalArrangement = Arrangement.spacedBy(space = 14.dp),
        modifier = modifier
    ) {

        // 设备发现与刷新进度
        SectionHeading(
            number = "02",
            title = "选择附近设备",
        ) {

            TextButton(
                onClick = onRefreshNearbyPeers,
                enabled = hasLocalNetworkPermission && !isRefreshing,
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {

                if (isRefreshing) {

                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(size = 16.dp)
                    )

                } else {

                    Icon(
                        painter = painterResource(id = R.drawable.material_symbols_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(size = 18.dp)
                    )

                }
                HorizontalSpacer(width = 5.dp)
                Text(text = if (isRefreshing) "搜索中" else "刷新")

            }

        }

        // 已发现设备与空列表提示
        if (peers.isEmpty()) {

            Text(
                text = if (isRefreshing) "正在寻找附近的设备…" else "等待附近设备出现",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )

        } else {

            peers.forEach { peer ->

                key(peer.id) {

                    NearbyPeerCard(
                        peer = peer,
                        canSend = canSend,
                        onClick = {

                            onSelectSendPeer(peer)

                        },
                    )

                }

            }

        }

        // 无法通过广播发现设备时仍可输入地址
        TextButton(
            onClick = onRequestManualConnection,
            enabled = hasLocalNetworkPermission,
        ) {

            Icon(
                painter = painterResource(id = R.drawable.material_symbols_add),
                contentDescription = null,
                modifier = Modifier.size(size = 18.dp)
            )
            HorizontalSpacer(width = 6.dp)
            Text(text = "手动连接其他设备")

        }

    }

}

/** 预览正在搜索且尚未发现设备时的进度与手动连接入口。 */
@Preview(showBackground = true)
@Composable
private fun NearbyPeersSectionPreview() {

    MaterialTheme {

        NearbyPeersSection(
            peers = emptyList(),
            canSend = false,
            hasLocalNetworkPermission = true,
            isRefreshing = true,
            onRefreshNearbyPeers = {},
            onSelectSendPeer = {},
            onRequestManualConnection = {},
        )

    }

}
