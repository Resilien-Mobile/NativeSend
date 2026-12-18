package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

// 竖向留白
/**
 * 在竖向布局中插入指定高度的空白，供页面和公共组件统一使用。
 *
 * @param height 需要插入的非负竖向空白高度，单位为 dp。
 */
@Composable
fun VerticalSpacer(
    height: Dp,
) {

    Spacer(
        modifier = Modifier.height(height = height),
    )

}

// 横向留白
/**
 * 在横向布局中插入指定宽度的空白，供页面和公共组件统一使用。
 *
 * @param width 需要插入的非负横向空白宽度，单位为 dp。
 */
@Composable
fun HorizontalSpacer(
    width: Dp,
) {

    Spacer(
        modifier = Modifier.width(width = width),
    )

}
