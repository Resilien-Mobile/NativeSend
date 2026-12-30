package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.formatBytes

/**
 * 展示待发送项目的类型、名称和容量。
 *
 * @param modifier 应用于整行，内部保留与列表标题对齐的间距。
 * @param sharedFile 用户已选择的文件、照片或文字。
 * @param onRemoveSelectedFile 用户点击移除按钮时请求从待发送列表中移除此项。
 */
@Composable
fun SelectedFileRow(
    modifier: Modifier = Modifier,
    sharedFile: SharedFile,
    onRemoveSelectedFile: () -> Unit,
) {

    // 内存中的文字优先于普通文件类型
    val fileIcon = when {

        sharedFile.text != null -> R.drawable.material_symbols_text_fields
        sharedFile.mimeType.startsWith(prefix = "image/") -> R.drawable.material_symbols_photo_library
        else -> R.drawable.material_symbols_insert_drive_file

    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space = 12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = 18.dp,
                end = 8.dp,
                top = 6.dp,
                bottom = 6.dp,
            )
    ) {

        Icon(
            painter = painterResource(id = fileIcon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(size = 22.dp)
        )
        Column(modifier = Modifier.weight(weight = 1f)) {

            Text(
                text = sharedFile.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatBytes(bytes = sharedFile.size),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

        }
        IconButton(
            onClick = onRemoveSelectedFile,
            modifier = Modifier.size(size = 40.dp)
        ) {

            Icon(
                painter = painterResource(id = R.drawable.material_symbols_close),
                contentDescription = "移除 ${sharedFile.name}",
                modifier = Modifier.size(size = 18.dp)
            )

        }

    }

}

/** 预览待发送列表中的图片和移除按钮。 */
@Preview
@Composable
private fun SelectedFileRowPreview() {

    MaterialTheme {

        Surface {

            SelectedFileRow(
                sharedFile = SharedFile(
                    name = "海边.jpg",
                    size = 2_670_592,
                    mimeType = "image/jpeg",
                ),
                onRemoveSelectedFile = {},
            )

        }

    }

}
