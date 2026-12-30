package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.uistate.resolveIncomingCharactersUri

/**
 * 复用文本复制与可选链接打开按钮；审批期间只传复制动作，保存完成后才允许打开外部应用。
 *
 * ```kotlin
 * ReceivedCharactersActions(
 *     characters = receivedCharacters.characters,
 *     onCopyCharacters = onCopy,
 *     onOpenUri = onOpen,
 * )
 * ```
 *
 * @param modifier 复制与打开按钮所在操作行的布局参数。
 * @param characters 已证明完整的文本，用于判断是否展示 URI 打开按钮；不会复制预览片段或本机文件地址。
 * @param onCopyCharacters 用户主动点击复制时触发，由根布局执行平台剪贴板操作。
 * @param onOpenUri 可选的用户打开动作；仅非空且正文为受支持单个 URI 时显示按钮，不自动触发。
 */
@Composable
fun ReceivedCharactersActions(
    modifier: Modifier = Modifier,
    characters: String,
    onCopyCharacters: () -> Unit,
    onOpenUri: (() -> Unit)? = null,
) {

    Row(
        horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
        modifier = modifier
    ) {

        TextButton(onClick = onCopyCharacters) {

            Text(text = "复制")

        }

        // 审批阶段不提供打开入口，跳过长文本的 URI 解析。
        if (onOpenUri != null) {

            val canOpenUri = remember(key1 = characters) {

                resolveIncomingCharactersUri(characters = characters) != null

            }
            if (canOpenUri) {

                TextButton(onClick = onOpenUri) {

                    Text(text = "打开")

                }

            }

        }

    }

}

/** 预览完整网址对应的复制与打开操作。 */
@Preview(showBackground = true)
@Composable
private fun ReceivedCharactersActionsPreview() {

    MaterialTheme {

        ReceivedCharactersActions(
            characters = "https://example.com",
            onCopyCharacters = {},
            onOpenUri = {},
        )

    }

}
