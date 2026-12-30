package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * 展示内容分区标题与可选编号，右侧插槽承载该分区的操作或数量。
 *
 * ```kotlin
 * SectionHeading(number = "01", title = "选择分享内容")
 * ```
 *
 * @param modifier 分区标题行的附加布局约束。
 * @param number 可选的分区编号；为 null 时不显示编号，也不保留编号间距。
 * @param title 分区主标题，占用右侧操作之外的剩余横向空间。
 * @param trailingContent 可选的右侧操作或数量组合插槽，为 null 时只显示编号和标题。
 */
@Composable
fun SectionHeading(
    modifier: Modifier = Modifier,
    number: String?,
    title: String,
    trailingContent: @Composable (() -> Unit)? = null,
) {

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space = 10.dp),
        modifier = modifier.fillMaxWidth()
    ) {

        if (number != null) {

            Text(
                text = number,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
            )

        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(weight = 1f)
        )
        trailingContent?.invoke()

    }

}

/** 预览分区编号、标题和数量的排布。 */
@Preview(showBackground = true)
@Composable
private fun SectionHeadingPreview() {

    MaterialTheme {

        SectionHeading(
            number = "01",
            title = "选择分享内容",
        ) {

            Text("2 个项目")

        }

    }

}
