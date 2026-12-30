package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.SectionHeading

/**
 * 横向浏览分享入口，在轮播下方展示待发送列表，移除最后一个项目时收起。
 *
 * @param modifier 应用于选择入口和待发送列表所在的整个分区。
 * @param selectedFiles 调用方维护的待发送内容，按选择顺序展示。
 * @param onPickFiles 点击文件入口时请求系统文件选择器。
 * @param onPickMedia 点击照片入口时请求系统媒体选择器。
 * @param onRequestTextInput 点击文字入口时请求文字输入弹窗。
 * @param onReadClipboard 仅在用户点击剪贴板入口时请求读取剪贴板。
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
    onReadClipboard: () -> Unit,
    onClearSelectedFiles: () -> Unit,
    onRemoveSelectedFile: (sharedFileId: String) -> Unit,
) {

    // 轮播数量与入口顺序由同一份列表决定，拖动只改变位置，不触发选择。
    val shareContentPickers = listOf<@Composable (Shape) -> Unit>(
        { itemShape ->

            ShareContentPickerTile(
                title = "文件",
                iconRes = R.drawable.material_symbols_folder_open,
                shape = itemShape,
                onClick = onPickFiles,
            )

        },
        { itemShape ->

            ShareContentPickerTile(
                title = "照片",
                iconRes = R.drawable.material_symbols_photo_library,
                shape = itemShape,
                onClick = onPickMedia,
            )

        },
        { itemShape ->

            ShareContentPickerTile(
                title = "文字",
                iconRes = R.drawable.material_symbols_text_fields,
                shape = itemShape,
                onClick = onRequestTextInput,
            )

        },
        { itemShape ->

            ShareContentPickerTile(
                title = "剪贴板",
                iconRes = R.drawable.material_symbols_content_paste,
                shape = itemShape,
                onClick = onReadClipboard,
            )

        },
    )
    val carouselState = rememberCarouselState(itemCount = { shareContentPickers.size })

    // 让缩略项也能容纳最长的三个汉字。大字体下允许横滑查看更多入口。
    val titleFontSize = MaterialTheme.typography.titleSmall.fontSize
    val minimumItemWidth = with(LocalDensity.current) {

        (titleFontSize.toDp() * 3 + 10.dp).coerceAtLeast(minimumValue = 52.dp)

    }

    Column(
        verticalArrangement = Arrangement.spacedBy(space = 14.dp),
        modifier = modifier
    ) {

        SectionHeading(
            number = "01",
            title = "选择分享内容",
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {

            // 常规手机宽度下展示两个完整入口，另两个由轮播收窄，保留拖动空间。
            val preferredItemWidth = (maxWidth * 0.28f).coerceAtLeast(minimumValue = minimumItemWidth + 16.dp)
            HorizontalMultiBrowseCarousel(
                state = carouselState,
                preferredItemWidth = preferredItemWidth,
                itemSpacing = 8.dp,
                minSmallItemWidth = minimumItemWidth,
                maxSmallItemWidth = minimumItemWidth,
                modifier = Modifier.fillMaxWidth()
            ) { itemIndex ->

                val itemShape = rememberMaskShape(shape = RoundedCornerShape(size = 24.dp))
                shareContentPickers[itemIndex](itemShape)

            }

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
            onReadClipboard = {},
            onClearSelectedFiles = {},
            onRemoveSelectedFile = {},
        )

    }

}
