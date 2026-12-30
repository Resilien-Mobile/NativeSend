package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.component.common.HorizontalSpacer
import com.baidaidai.nativesend.ui.component.common.ReceivedCharactersActions
import com.baidaidai.nativesend.ui.component.common.TransferConfirmationButtons
import com.baidaidai.nativesend.ui.component.common.VerticalSpacer
import com.baidaidai.nativesend.ui.component.common.formatBytes
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch

/**
 * @param modifier 应用于前台审批清单与操作区域。
 * @param incomingRequest 当前待审批批次，设备与总大小由收发面板展示。
 * @param hideBeforeReject 明确拒绝后等待当前面板滑出。切到后台或面板销毁时中止动画，仍提交拒绝。
 * @param onRespondToRequest 每个申请只提交一次决定，接收立即生效，拒绝在滑出动画结束或中断时提交。
 * @param onCopyIncomingCharacters 点击复制时回传本批次和文件标识，复制完整正文不改变申请状态。
 */
@Composable
fun ReceiveConfirmationContent(
    modifier: Modifier = Modifier,
    incomingRequest: IncomingRequest,
    hideBeforeReject: suspend () -> Unit,
    onRespondToRequest: (incomingRequestId: String, isAccepted: Boolean) -> Unit,
    onCopyIncomingCharacters: (incomingRequestId: String, sharedFileId: String) -> Unit,
) {

    // 首次选择立即锁定当前申请，避免按钮尚未重组时另一项操作也生效。
    val requestId = incomingRequest.id
    var hasResponded by remember(key1 = requestId) {

        mutableStateOf(value = false)

    }
    val rejectionScope = rememberCoroutineScope()
    LifecycleEventEffect(event = Lifecycle.Event.ON_PAUSE) {

        // 后台可能暂停动画帧，取消滑出后由 finally 交付用户已作出的拒绝决定。
        rejectionScope.coroutineContext.cancelChildren()

    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth()
    ) {

        // 清单独立滚动，大批量文件不会把确认按钮推到面板之外。
        LazyColumn(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 232.dp)
        ) {

            items(
                items = incomingRequest.files,
                key = { sharedFile -> sharedFile.id },
            ) { sharedFile ->

                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {

                    Text(
                        text = sharedFile.name,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(
                            weight = 1f,
                            fill = false,
                        )
                    )
                    if (incomingRequest.files.size > 1) {

                        HorizontalSpacer(12.dp)
                        Text(
                            text = formatBytes(bytes = sharedFile.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                    }

                }
                sharedFile.text?.let { characters ->

                    VerticalSpacer(8.dp)
                    Text(
                        text = characters,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                    ReceivedCharactersActions(
                        characters = characters,
                        onCopyCharacters = {

                            if (!hasResponded) onCopyIncomingCharacters(requestId, sharedFile.id)

                        },
                    )

                }

            }

        }

        VerticalSpacer(24.dp)
        TransferConfirmationButtons(
            secondaryLabel = "拒绝",
            primaryLabel = "接收",
            onSecondaryClick = {

                if (!hasResponded) {

                    hasResponded = true
                    // 先进入保护区再等待动画。即使组合立刻销毁，回调也仅作用于点击时的申请。
                    rejectionScope.launch(start = CoroutineStart.UNDISPATCHED) {

                        try {

                            hideBeforeReject()

                        } finally {

                            onRespondToRequest(requestId, false)

                        }

                    }

                }

            },
            onPrimaryClick = {

                if (!hasResponded) {

                    hasResponded = true
                    onRespondToRequest(requestId, true)

                }

            },
            areActionsEnabled = !hasResponded,
        )

    }

}

/** 预览含可复制文本的接收申请。 */
@Preview(showBackground = true)
@Composable
private fun ReceiveConfirmationContentPreview() {

    MaterialTheme {

        ReceiveConfirmationContent(
            incomingRequest = IncomingRequest(
                id = "incoming",
                peer = Peer(
                    fingerprint = "tablet",
                    alias = "我的平板",
                    ip = "192.168.1.10",
                ),
                files = listOf(
                    SharedFile(
                        id = "incoming-text",
                        name = "文字.txt",
                        size = 9L,
                        mimeType = "text/plain",
                        text = "你好！",
                    ),
                ),
            ),
            hideBeforeReject = {},
            onRespondToRequest = { _, _ -> },
            onCopyIncomingCharacters = { _, _ -> },
        )

    }

}
