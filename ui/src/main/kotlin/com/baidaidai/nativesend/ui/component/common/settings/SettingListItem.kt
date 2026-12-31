package com.baidaidai.nativesend.ui.component.common.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.R

/**
 * 统一只读信息、设置入口与开关的图标、标题、说明和背景。整行交互由调用方通过修饰符提供。
 *
 * ```kotlin
 * SettingListItem(
 *     iconRes = R.drawable.material_symbols_download,
 *     title = "允许接收文件",
 *     subtitle = "关闭接收时也会关闭前台服务",
 *     trailingContent = { Switch(checked = isEnabled, onCheckedChange = null) },
 *     modifier = Modifier.toggleable(value = isEnabled, onValueChange = onCheckedChange)
 * )
 * ```
 *
 * @param modifier 行的布局与交互修饰符，负责点击或切换语义。
 * @param iconRes 左侧装饰图标资源。
 * @param title 设置项名称。
 * @param subtitle 当前值或必要的操作说明。省略时仅显示标题，不为副标题预留空间。
 * @param subtitleMaxLines 说明的最大行数，超出显示省略号，默认完整展示。
 * @param trailingContent 行尾的装饰图标或由整行控制的开关。只读信息可省略。
 */
@Composable
fun SettingListItem(
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String? = null,
    subtitleMaxLines: Int = Int.MAX_VALUE,
    trailingContent: @Composable (() -> Unit)? = null,
) {

    ListItem(
        supportingContent = subtitle?.let { description ->

            {

                Text(
                    text = description,
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )

            }

        },
        leadingContent = {

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )

        },
        trailingContent = trailingContent,
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        modifier = modifier.fillMaxWidth()
    ) {

        Text(text = title)

    }

}

/** 预览设置列表的基本排版和尾部插槽。 */
@Preview(showBackground = true)
@Composable
private fun SettingListItemPreview() {

    MaterialTheme {

        SettingListItem(
            iconRes = R.drawable.material_symbols_router,
            title = "网络端口",
        ) {

            Text("53317")

        }

    }

}
