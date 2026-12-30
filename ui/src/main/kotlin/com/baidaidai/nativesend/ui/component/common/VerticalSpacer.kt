package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 在竖向布局中插入指定高度的空白，供页面和公共组件统一使用。
 *
 * ```kotlin
 * VerticalSpacer(8.dp)
 * ```
 *
 * @param height 需要插入的非负竖向空白高度，单位为 dp。
 * @param modifier 调用方提供的附加布局约束。
 */
@Composable
fun VerticalSpacer(
    height: Dp,
    modifier: Modifier = Modifier,
) {

    Spacer(
        modifier = modifier.height(height = height)
    )

}

/** 对比文字之间的留白。 */
@Preview(showBackground = true)
@Composable
private fun VerticalSpacerPreview() {

    MaterialTheme {

        Column {

            Text("上方")
            VerticalSpacer(8.dp)
            Text("下方")

        }

    }

}
