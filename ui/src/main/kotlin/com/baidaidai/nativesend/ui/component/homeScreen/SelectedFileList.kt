package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.component.common.VerticalSpacer
import com.baidaidai.nativesend.ui.component.common.formatBytes
import com.baidaidai.nativesend.ui.theme.homeCardColor

/**
 * 展示待发送内容的总容量，并允许逐项移除或全部清空。
 *
 * @param modifier 应用于待发送列表卡片。
 * @param selectedFiles 当前选择的项目及其稳定标识，每个标识只出现一次。
 * @param onClearSelectedFiles 用户点击清空时请求移除全部项目。
 * @param onRemoveSelectedFile 用户点击某项的移除按钮时回传项目标识。
 */
@Composable
fun SelectedFileList(
    modifier: Modifier = Modifier,
    selectedFiles: List<SharedFile>,
    onClearSelectedFiles: () -> Unit,
    onRemoveSelectedFile: (sharedFileId: String) -> Unit,
) {

    val totalSize = formatBytes(
        bytes = selectedFiles.sumOf { sharedFile -> sharedFile.size },
    )

    Surface(
        shape = RoundedCornerShape(size = 24.dp),
        color = MaterialTheme.colorScheme.homeCardColor,
        modifier = modifier
    ) {

        Column {

            // 总容量与批量清空
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 18.dp,
                        end = 8.dp,
                        top = 6.dp,
                    )
            ) {

                Text(
                    text = "待发送 · $totalSize",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(weight = 1f)
                )
                TextButton(onClick = onClearSelectedFiles) {

                    Text(text = "清空")

                }

            }

            // 项目移除后保留其他行的组合身份
            selectedFiles.forEach { sharedFile ->

                key(sharedFile.id) {

                    SelectedFileRow(
                        sharedFile = sharedFile,
                        onRemoveSelectedFile = {

                            onRemoveSelectedFile(sharedFile.id)

                        },
                    )

                }

            }
            VerticalSpacer(height = 8.dp)

        }

    }

}

/** 预览文件与文字同时待发送的列表。 */
@Preview(showBackground = true)
@Composable
private fun SelectedFileListPreview() {

    MaterialTheme {

        SelectedFileList(
            selectedFiles = listOf(
                SharedFile(
                    name = "手册.pdf",
                    size = 1_048_576,
                    mimeType = "application/pdf",
                ),
                SharedFile(
                    name = "问候.txt",
                    size = 6,
                    mimeType = "text/plain",
                    text = "你好",
                ),
            ),
            onClearSelectedFiles = {},
            onRemoveSelectedFile = {},
        )

    }

}
