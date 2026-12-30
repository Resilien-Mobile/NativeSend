package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.theme.homeCardColor

/**
 * 展示中控的内容选择入口，调用方负责打开选择器或输入弹窗。
 *
 * ```kotlin
 * ShareContentPickerTile(
 *     title = "文件",
 *     iconRes = R.drawable.material_symbols_folder_open,
 *     onClick = onPickFiles,
 * )
 * ```
 *
 * @param modifier 应用于可点击卡片，卡片填满可用宽度。
 * @param title 内容类型的主文案，例如文件、照片或文字。
 * @param iconRes 代表内容类型的装饰图标资源，不重复朗读标题。
 * @param shape 入口外形。在轮播内由调用方传入随滚动变化的遮罩形状。
 * @param onClick 用户点击入口时请求选择或输入对应内容。
 */
@Composable
fun ShareContentPickerTile(
    modifier: Modifier = Modifier,
    title: String,
    @DrawableRes iconRes: Int,
    shape: Shape = RoundedCornerShape(size = 24.dp),
    onClick: () -> Unit,
) {

    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.homeCardColor,
        modifier = modifier
            .fillMaxWidth()
            .semantics { role = Role.Button }
    ) {

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space = 12.dp),
            modifier = Modifier.padding(
                horizontal = 5.dp,
                vertical = 22.dp,
            )
        ) {

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size = 28.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
            )

        }

    }

}

/** 预览中控的照片与视频入口。 */
@Preview(widthDp = 104)
@Composable
private fun ShareContentPickerTilePreview() {

    MaterialTheme {

        ShareContentPickerTile(
            title = "照片",
            iconRes = R.drawable.material_symbols_photo_library,
            onClick = {},
        )

    }

}
