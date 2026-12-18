package com.baidaidai.nativesend.ui.components.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

// 内容分区标题
/**
 * 展示内容分区标题与可选编号，右侧插槽承载该分区的操作或数量。
 *
 * @param number 可选的分区编号；为 null 时不显示编号，也不保留编号间距。
 * @param title 分区主标题，占用右侧操作之外的剩余横向空间。
 * @param trailingContent 可选的右侧操作或数量组合插槽，为 null 时只显示编号和标题。
 */
@Composable
fun SectionHeading(
    number: String?,
    title: String,
    trailingContent: @Composable (() -> Unit)? = null,
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(space = 10.dp),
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
            modifier = Modifier.weight(weight = 1f),
        )
        trailingContent?.invoke()

    }

}

// 在线状态标记
/**
 * 以圆点、颜色和文字展示本机在线状态，颜色跟随 Material 主题。
 *
 * @param isDeviceOnline 本机是否处于可用监听状态，决定圆点与容器使用在线或离线颜色。
 * @param label 与当前在线状态对应的可见说明，由调用方提供。
 */
@Composable
fun StatusPill(
    isDeviceOnline: Boolean,
    label: String,
) {

    Surface(
        color = if (isDeviceOnline) {

            MaterialTheme.colorScheme.primaryContainer

        } else {

            MaterialTheme.colorScheme.surfaceContainerHigh

        },
        shape = CircleShape,
    ) {

        Row(
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 6.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space = 6.dp),
        ) {

            Box(
                modifier = Modifier
                    .size(size = 6.dp)
                    .background(
                        color = if (isDeviceOnline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape,
                    ),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isDeviceOnline) {

                    MaterialTheme.colorScheme.onPrimaryContainer

                } else {

                    MaterialTheme.colorScheme.onSurfaceVariant

                },
            )

        }

    }

}

// 通用图标容器
/**
 * 使用统一圆角与背景承载图标，containerColor 明确控制容器颜色。
 *
 * @param iconRes 容器中居中展示的装饰性 drawable 资源 ID。
 * @param containerColor 圆角图标容器的背景色，图标本身沿用主题主色。
 * @param modifier 应用到图标容器的尺寸与布局约束，调用方需指定所需大小。
 */
@Composable
fun IconTile(
    @DrawableRes iconRes: Int,
    containerColor: Color,
    modifier: Modifier,
) {

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(size = 18.dp),
        color = containerColor,
    ) {

        Box(contentAlignment = Alignment.Center) {

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(size = 24.dp),
                tint = MaterialTheme.colorScheme.primary,
            )

        }

    }

}
