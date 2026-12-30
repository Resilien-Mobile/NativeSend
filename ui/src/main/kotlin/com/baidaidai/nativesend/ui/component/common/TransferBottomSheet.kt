package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.ui.uistate.TransferSheetState
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 收发共用的设备、清单摘要与批次进度。审批期间必须明确选择，传输中仅允许主动取消。
 * 宿主按会话隔离状态和记录，背景使用同一份展开比例。
 *
 * ```kotlin
 * TransferBottomSheet(
 *     transferSheetState = sendingSheet,
 *     transferRecords = sendingRecords,
 *     onCancelTransfer = onCancel,
 *     onDismiss = onDismiss,
 *     onExpansionChanged = onExpansionChanged,
 * ) { closeSheet, _ ->
 *     TransferConfirmationButtons(
 *         secondaryLabel = "取消",
 *         primaryLabel = "开始发送",
 *         onSecondaryClick = closeSheet,
 *         onPrimaryClick = onSend,
 *     )
 * }
 * ```
 *
 * @param modifier 应用于面板外层。
 * @param transferSheetState 当前方向、设备、清单及批次生命周期，由中控持有。
 * @param transferRecords 仅当前批次的文件记录，写满字节不代表整批成功。
 * @param onCancelTransfer 用户点击取消传输时请求中止当前批次。
 * @param onDismiss 手动关闭或成功满十秒后清理当前面板，不用于拒绝申请。
 * @param onExpansionChanged 向宿主报告可见比例，关闭和离开组合时恢复为零。
 * @param confirmationContent 发送时通过 closeSheet 关闭面板并清理状态，接收时仅在明确拒绝后调用 hideBeforeReject 等待滑出。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferBottomSheet(
    modifier: Modifier = Modifier,
    transferSheetState: TransferSheetState,
    transferRecords: List<TransferRecord>,
    onCancelTransfer: () -> Unit,
    onDismiss: () -> Unit,
    onExpansionChanged: (Float) -> Unit,
    confirmationContent: @Composable (closeSheet: () -> Unit, hideBeforeReject: suspend () -> Unit) -> Unit,
) {

    val isTransferring = transferSheetState.isTransferring
    val completedAt = transferSheetState.completedAt
    val canDismiss = transferSheetState.canDismiss

    // 仅允许展开和隐藏，避免在较矮窗口中停留在半展开状态。
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val sheetScope = rememberCoroutineScope()
    val dismissSheet by rememberUpdatedState(newValue = onDismiss)
    val updateExpansion by rememberUpdatedState(newValue = onExpansionChanged)
    val closeSheet: () -> Unit = {

        sheetScope.launch {

            sheetState.hide()
            dismissSheet()

        }

    }

    // 与 Material 面板的隐藏、展开锚点使用同一窗口高度，键盘和多窗口变化时重新测量。
    var windowHeight by remember { mutableIntStateOf(value = 0) }
    var sheetHeight by remember { mutableIntStateOf(value = 0) }
    LaunchedEffect(key1 = sheetState) {

        try {

            snapshotFlow {

                if (sheetHeight > 0 && sheetState.hasExpandedState) {

                    val visibleHeight = windowHeight - sheetState.requireOffset()
                    (visibleHeight / sheetHeight).coerceIn(
                        minimumValue = 0f,
                        maximumValue = 1f,
                    )

                } else {

                    0f

                }

            }
                .collect { fraction -> updateExpansion(fraction) }

        } finally {

            updateExpansion(0f)

        }

    }

    // 从整批成功时计时。旋转屏幕或临时让出其他面板不会重置十秒。
    LaunchedEffect(key1 = completedAt) {

        if (completedAt == null) return@LaunchedEffect
        delay(duration = 10.seconds - completedAt.elapsedNow())
        sheetState.hide()
        dismissSheet()

    }

    // 背景的模糊和遮罩由宿主同步绘制，不叠加第二层遮罩。
    ModalBottomSheet(
        onDismissRequest = { if (canDismiss) dismissSheet() },
        dragHandle = if (canDismiss) {

            { BottomSheetDefaults.DragHandle() }

        } else {

            null

        },
        sheetState = sheetState,
        sheetGesturesEnabled = canDismiss,
        scrimColor = Color.Transparent,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = canDismiss,
            shouldDismissOnClickOutside = canDismiss,
        ),
        modifier = modifier.onGloballyPositioned { coordinates ->

            windowHeight = coordinates.findRootCoordinates().size.height
            sheetHeight = coordinates.size.height

        }
    ) {

        // Material 的拉条槽自带点击收起行为，审批和传输阶段只保留同款静态标记。
        if (!canDismiss) {

            BottomSheetDefaults.DragHandle(
                modifier = Modifier
                    .align(alignment = Alignment.CenterHorizontally)
                    .clearAndSetSemantics {}
            )

        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(state = rememberScrollState())
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    bottom = 24.dp,
                )
        ) {

            VerticalSpacer(12.dp)
            if (isTransferring || completedAt != null) {

                TransferProgressColumn(
                    transferSheetState = transferSheetState,
                    transferRecords = transferRecords,
                    modifier = Modifier.fillMaxWidth()
                )
                VerticalSpacer(24.dp)
                FilledTonalButton(
                    onClick = if (isTransferring) onCancelTransfer else closeSheet,
                    enabled = !isTransferring || transferSheetState.sessionId != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {

                    Text(text = if (isTransferring) "取消传输" else "完成")

                }

            } else {

                TransferConfirmationHeader(transferSheetState = transferSheetState)
                VerticalSpacer(28.dp)
                confirmationContent(closeSheet, sheetState::hide)

            }

        }

    }

}

/** 预览发送面板的确认阶段。 */
@Preview
@Composable
private fun TransferBottomSheetPreview() {

    MaterialTheme {

        TransferBottomSheet(
            transferSheetState = TransferSheetState(
                direction = Direction.Send,
                peer = Peer(
                    fingerprint = "preview",
                    alias = "客厅电脑",
                    ip = "192.168.1.10",
                    deviceType = "desktop",
                ),
                sharedFiles = listOf(
                    SharedFile(
                        name = "资料.pdf",
                        size = 1_048_576,
                    ),
                ),
            ),
            transferRecords = emptyList(),
            onCancelTransfer = {},
            onDismiss = {},
            onExpansionChanged = {},
        ) { closeSheet, _ ->

            TransferConfirmationButtons(
                secondaryLabel = "取消",
                primaryLabel = "开始发送",
                onSecondaryClick = closeSheet,
                onPrimaryClick = {},
            )

        }

    }

}
