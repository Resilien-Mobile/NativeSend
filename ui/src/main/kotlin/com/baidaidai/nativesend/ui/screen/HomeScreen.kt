package com.baidaidai.nativesend.ui.screen

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.ui.component.common.ActiveTransferList
import com.baidaidai.nativesend.ui.component.common.PermissionCard
import com.baidaidai.nativesend.ui.component.common.ScreenContent
import com.baidaidai.nativesend.ui.component.homeScreen.NearbyPeersSection
import com.baidaidai.nativesend.ui.component.homeScreen.ShareContentSection
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog

/**
 * 组合分享内容、附近设备和活动传输，页面自行消费布局传入的内容留白。
 *
 * @param nativeSendHomeScreenViewModel 根布局共享的中控实例，提供独立数据流并处理用户操作。
 * @param contentPadding 根布局提供的顶栏、安全区与悬浮底栏避让，由页面滚动容器自行消费。
 */
@Composable
fun HomeScreen(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    contentPadding: PaddingValues,
) {

    // 局域网授权与设备搜索
    val hasLocalNetworkPermission by nativeSendHomeScreenViewModel.hasLocalNetworkPermission
        .collectAsStateWithLifecycle()
    val isRefreshing by nativeSendHomeScreenViewModel.isRefreshing
        .collectAsStateWithLifecycle()

    // 选中的内容和实际传输进度
    val selectedFiles by nativeSendHomeScreenViewModel.selectedFiles
        .collectAsStateWithLifecycle()
    val transferState by nativeSendHomeScreenViewModel.transferState
        .collectAsStateWithLifecycle()

    ScreenContent(contentPadding = contentPadding) {

        // 分享标题与授权提示
        Text(
            text = "即刻分享。",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
        )
        if (!hasLocalNetworkPermission) {

            PermissionCard(
                onRequestLocalNetworkPermission = nativeSendHomeScreenViewModel::requestLocalNetworkPermission,
            )

        }

        // 内容选择与待发送项目
        ShareContentSection(
            selectedFiles = selectedFiles,
            onPickFiles = nativeSendHomeScreenViewModel::pickFiles,
            onPickMedia = nativeSendHomeScreenViewModel::pickMedia,
            onRequestTextInput = {

                nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.Text)

            },
            onReadClipboard = nativeSendHomeScreenViewModel::readClipboard,
            onClearSelectedFiles = nativeSendHomeScreenViewModel::clearSelectedFiles,
            onRemoveSelectedFile = nativeSendHomeScreenViewModel::removeSelectedFile,
        )

        // 附近设备与手动连接
        NearbyPeersSection(
            peers = transferState.peers,
            canSend = selectedFiles.isNotEmpty(),
            hasLocalNetworkPermission = hasLocalNetworkPermission,
            isRefreshing = isRefreshing,
            onRefreshNearbyPeers = nativeSendHomeScreenViewModel::refreshNearbyPeers,
            onSelectSendPeer = nativeSendHomeScreenViewModel::selectSendPeer,
            onRequestManualConnection = {

                nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.Connect)

            },
        )

        // 活动传输与取消操作
        ActiveTransferList(
            transferState = transferState,
            onCancelTransfer = nativeSendHomeScreenViewModel::cancelTransfer,
        )

    }

}
