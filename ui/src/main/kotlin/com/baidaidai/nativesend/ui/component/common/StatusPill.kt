package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * 以圆点、颜色和文字展示本机在线状态，颜色跟随 Material 主题。
 *
 * ```kotlin
 * StatusPill(isDeviceOnline = true, label = "本机在线")
 * ```
 *
 * @param modifier 在线状态容器的位置与大小。
 * @param isDeviceOnline 本机是否处于可用监听状态，决定圆点与容器使用在线或离线颜色。
 * @param label 与当前在线状态对应的可见说明，由调用方提供。
 */
@Composable
fun StatusPill(
    modifier: Modifier = Modifier,
    isDeviceOnline: Boolean,
    label: String,
) {

    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (isDeviceOnline) {

            colors.primaryContainer

        } else {

            colors.surfaceContainerHigh

        },
        shape = CircleShape,
        modifier = modifier
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space = 6.dp),
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 6.dp,
            )
        ) {

            Box(
                modifier = Modifier
                    .size(size = 6.dp)
                    .background(
                        color = if (isDeviceOnline) colors.primary else colors.outline,
                        shape = CircleShape,
                    )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isDeviceOnline) {

                    colors.onPrimaryContainer

                } else {

                    colors.onSurfaceVariant

                },
            )

        }

    }

}

/** 预览本机在线时的标题栏标记。 */
@Preview(showBackground = true)
@Composable
private fun StatusPillPreview() {

    MaterialTheme {

        StatusPill(isDeviceOnline = true, label = "本机在线")

    }

}
