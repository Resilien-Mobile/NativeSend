package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.uistate.resolveIncomingCharactersUri

/**
 * 复用文本复制与可选链接打开按钮；审批期间只传复制动作，保存完成后才允许打开外部应用。
 *
 * @param characters 已证明完整的文本，用于判断是否展示 URI 打开按钮；不会复制预览片段或本机文件地址。
 * @param onCopyCharacters 用户主动点击复制时触发，由根布局执行平台剪贴板操作。
 * @param onOpenUri 可选的用户打开动作；仅非空且正文为受支持单个 URI 时显示按钮，不自动触发。
 */
@Composable
fun ReceivedCharactersActions(
    characters: String,
    onCopyCharacters: () -> Unit,
    onOpenUri: (() -> Unit)? = null,
) {

    Row(horizontalArrangement = Arrangement.spacedBy(space = 8.dp)) {

        TextButton(onClick = onCopyCharacters) {

            Text(text = "复制")

        }
        if (onOpenUri != null && resolveIncomingCharactersUri(characters = characters) != null) {

            TextButton(onClick = onOpenUri) {

                Text(text = "打开")

            }

        }

    }

}
