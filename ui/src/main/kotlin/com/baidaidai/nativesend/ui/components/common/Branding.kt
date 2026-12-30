package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * 按调用方尺寸绘制 NativeSend 品牌标记，图标着色跟随当前主题。
 *
 * @param modifier 控制品牌画布尺寸和位置的修饰符；绘制按实际宽高等比例取点，调用方需提供有效尺寸。
 */
@Composable
fun BrandMark(
    modifier: Modifier
) {

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Canvas(modifier = modifier) {

        drawRoundRect(
            color = primary,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(x = size.width * .29f),
        )
        val stroke = Stroke(
            width = size.width * .065f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        drawLine(
            color = onPrimary,
            start = Offset(
                x = size.width * .25f,
                y = size.height * .6f,
            ),
            end = Offset(
                x = size.width * .72f,
                y = size.height * .32f,
            ),
            strokeWidth = stroke.width,
            cap = stroke.cap,
        )
        drawLine(
            color = onPrimary,
            start = Offset(
                x = size.width * .72f,
                y = size.height * .32f,
            ),
            end = Offset(
                x = size.width * .60f,
                y = size.height * .73f,
            ),
            strokeWidth = stroke.width,
            cap = stroke.cap,
        )
        drawLine(
            color = onPrimary,
            start = Offset(
                x = size.width * .25f,
                y = size.height * .6f,
            ),
            end = Offset(
                x = size.width * .45f,
                y = size.height * .66f,
            ),
            strokeWidth = stroke.width,
            cap = stroke.cap,
        )
        drawLine(
            color = onPrimary,
            start = Offset(
                x = size.width * .45f,
                y = size.height * .66f,
            ),
            end = Offset(
                x = size.width * .60f,
                y = size.height * .73f,
            ),
            strokeWidth = stroke.width,
            cap = stroke.cap,
        )
        drawLine(
            color = onPrimary,
            start = Offset(
                x = size.width * .45f,
                y = size.height * .66f,
            ),
            end = Offset(
                x = size.width * .72f,
                y = size.height * .32f,
            ),
            strokeWidth = stroke.width,
            cap = stroke.cap,
        )

    }

}
