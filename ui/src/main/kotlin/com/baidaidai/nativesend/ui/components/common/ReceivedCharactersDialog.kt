package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.uistate.HomeScreenActions
import com.baidaidai.nativesend.ui.uistate.ReceivedCharacters

/**
 * 为前台已保存的完整文本提供复制、合法 URI 打开和关闭，队列中的下一条由关闭动作继续展示。
 *
 * @param receivedCharacters 已提交保存且完整读取的正文与来源；所有按钮绑定同一记录标识。
 * @param homeScreenActions 处理用户复制、打开和关闭动作，平台错误沿页面独立错误流上报。
 */
@Composable
fun ReceivedCharactersDialog(
    receivedCharacters: ReceivedCharacters,
    homeScreenActions: HomeScreenActions,
) {

    // 每条接收正文保持独立的阅读位置
    val receivedCharactersScrollState = key(receivedCharacters.transferRecordId) {

        rememberScrollState()

    }

    ExpressiveDialog(
        onDismissRequest = {

            homeScreenActions.clearReceivedCharacters(transferRecordId = receivedCharacters.transferRecordId)

        },
        title = {

            Text(text = "收到文本")

        },
        subtitle = {

            Text(
                text = "${receivedCharacters.fileName} · 来自 ${receivedCharacters.peerName}",
                style = MaterialTheme.typography.bodySmall,
            )

        },
        content = {

            Column {

                Text(
                    text = receivedCharacters.characters,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(state = receivedCharactersScrollState),
                    style = MaterialTheme.typography.bodyMedium,
                )
                ReceivedCharactersActions(
                    characters = receivedCharacters.characters,
                    onCopyCharacters = {

                        homeScreenActions.copyReceivedCharacters(transferRecordId = receivedCharacters.transferRecordId)

                    },
                    onOpenUri = {

                        homeScreenActions.openReceivedUri(transferRecordId = receivedCharacters.transferRecordId)

                    },
                )

            }

        },
        confirmButton = {

            Button(
                onClick = {

                    homeScreenActions.clearReceivedCharacters(transferRecordId = receivedCharacters.transferRecordId)

                },
            ) {

                Text(text = "关闭")

            }

        },
    )

}
