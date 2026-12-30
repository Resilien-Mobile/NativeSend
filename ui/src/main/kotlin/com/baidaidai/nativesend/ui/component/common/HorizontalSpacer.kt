package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 在横向布局中插入指定宽度的空白，供页面和公共组件统一使用。
 *
 * ```kotlin
 * HorizontalSpacer(8.dp)
 * ```
 *
 * @param width 需要插入的非负横向空白宽度，单位为 dp。
 * @param modifier 调用方提供的附加布局约束。
 */
@Composable
fun HorizontalSpacer(
    width: Dp,
    modifier: Modifier = Modifier,
) {

    Spacer(
        modifier = modifier.width(width = width)
    )

}

/** 对比文字之间的留白。 */
@Preview(showBackground = true)
@Composable
private fun HorizontalSpacerPreview() {

    MaterialTheme {

        Row {

            Text("左侧")
            HorizontalSpacer(8.dp)
            Text("右侧")

        }

    }

}
