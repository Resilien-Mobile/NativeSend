package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * 收发审批共用的次要操作和主操作。由面板决定何时退出审批阶段。
 *
 * ```kotlin
 * TransferConfirmationButtons(
 *     secondaryLabel = "拒绝",
 *     primaryLabel = "接收",
 *     onSecondaryClick = onReject,
 *     onPrimaryClick = onAccept,
 * )
 * ```
 *
 * @param modifier 应用于整行按钮。
 * @param secondaryLabel 左侧取消或拒绝操作的文字。
 * @param primaryLabel 右侧确认操作的文字。
 * @param onSecondaryClick 点击次要操作时调用，不响应其他关闭手势。
 * @param onPrimaryClick 仅在用户主动确认时调用。
 * @param areActionsEnabled 当前批次是否仍可作出选择，审批决定提交期间同时禁用两个按钮。
 */
@Composable
fun TransferConfirmationButtons(
    modifier: Modifier = Modifier,
    secondaryLabel: String,
    primaryLabel: String,
    onSecondaryClick: () -> Unit,
    onPrimaryClick: () -> Unit,
    areActionsEnabled: Boolean = true,
) {

    Row(
        horizontalArrangement = Arrangement.spacedBy(space = 12.dp),
        modifier = modifier.fillMaxWidth()
    ) {

        FilledTonalButton(
            onClick = onSecondaryClick,
            enabled = areActionsEnabled,
            modifier = Modifier
                .weight(weight = 1f)
                .heightIn(min = 52.dp)
        ) {

            Text(text = secondaryLabel)

        }
        Button(
            onClick = onPrimaryClick,
            enabled = areActionsEnabled,
            modifier = Modifier
                .weight(weight = 1.6f)
                .heightIn(min = 52.dp)
        ) {

            Text(text = primaryLabel)

        }

    }

}

/** 预览前台接收的两种明确选择。 */
@Preview(showBackground = true)
@Composable
private fun TransferConfirmationButtonsPreview() {

    MaterialTheme {

        TransferConfirmationButtons(
            secondaryLabel = "拒绝",
            primaryLabel = "接收",
            onSecondaryClick = {},
            onPrimaryClick = {},
        )

    }

}
