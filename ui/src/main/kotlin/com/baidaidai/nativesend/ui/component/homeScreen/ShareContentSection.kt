package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.SectionHeading

/**
 * 展示文件、照片、文字入口和待发送列表，移除最后一个项目时收起。
 *
 * @param modifier 应用于选择入口和待发送列表所在的分区。
 * @param selectedFiles 调用方维护的待发送内容，按选择顺序展示。
 * @param onPickFiles 点击文件入口时请求系统文件选择器。
 * @param onPickMedia 点击照片入口时请求系统媒体选择器。
 * @param onRequestTextInput 点击文字入口时请求文字输入弹窗。
 * @param onClearSelectedFiles 用户点击清空时移除全部待发送项目。
 * @param onRemoveSelectedFile 用户点击单项移除按钮时回传该项目的标识。
 */
@Composable
fun ShareContentSection(
    modifier: Modifier = Modifier,
    selectedFiles: List<SharedFile>,
    onPickFiles: () -> Unit,
    onPickMedia: () -> Unit,
    onRequestTextInput: () -> Unit,
    onClearSelectedFiles: () -> Unit,
    onRemoveSelectedFile: (sharedFileId: String) -> Unit,
) {

    Column(
        verticalArrangement = Arrangement.spacedBy(space = 14.dp),
        modifier = modifier
    ) {

        SectionHeading(
            number = "01",
            title = "选择分享内容",
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {

            ShareContentPickerTile(
                title = "文件",
                iconRes = R.drawable.material_symbols_folder_open,
                onClick = onPickFiles,
                modifier = Modifier.weight(weight = 1f)
            )
            ShareContentPickerTile(
                title = "照片",
                iconRes = R.drawable.material_symbols_photo_library,
                onClick = onPickMedia,
                modifier = Modifier.weight(weight = 1f)
            )
            ShareContentPickerTile(
                title = "文字",
                iconRes = R.drawable.material_symbols_text_fields,
                onClick = onRequestTextInput,
                modifier = Modifier.weight(weight = 1f)
            )

        }
        AnimatedVisibility(visible = selectedFiles.isNotEmpty()) {

            SelectedFileList(
                selectedFiles = selectedFiles,
                onClearSelectedFiles = onClearSelectedFiles,
                onRemoveSelectedFile = onRemoveSelectedFile,
            )

        }

    }

}

/** 预览常规手机宽度下的横向分享入口。 */
@Preview(showBackground = true, widthDp = 344)
@Composable
private fun ShareContentSectionPreview() {

    MaterialTheme {

        ShareContentSection(
            selectedFiles = emptyList(),
            onPickFiles = {},
            onPickMedia = {},
            onRequestTextInput = {},
            onClearSelectedFiles = {},
            onRemoveSelectedFile = {},
        )

    }

}
