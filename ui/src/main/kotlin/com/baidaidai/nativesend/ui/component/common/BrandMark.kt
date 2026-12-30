package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * 按当前主题绘制 NativeSend 纸飞机标记，默认使用 32 dp 方形画布。
 *
 * ```kotlin
 * BrandMark(modifier = Modifier.size(size = 48.dp))
 * ```
 *
 * @param modifier 标记的位置和尺寸。建议指定等宽高，保持图形比例。
 */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
) {

    val backgroundColor = MaterialTheme.colorScheme.primary
    val planeColor = MaterialTheme.colorScheme.onPrimary
    Canvas(modifier = modifier.size(size = 32.dp)) {

        drawRoundRect(
            color = backgroundColor,
            cornerRadius = CornerRadius(x = size.width * .29f),
        )

        // 各条线段共用机翼和折线交点，随画布等比缩放。
        val leftWing = Offset(x = size.width * .25f, y = size.height * .60f)
        val nose = Offset(x = size.width * .72f, y = size.height * .32f)
        val rightWing = Offset(x = size.width * .60f, y = size.height * .73f)
        val fold = Offset(x = size.width * .45f, y = size.height * .66f)
        drawPoints(
            points = listOf(
                leftWing, nose,
                nose, rightWing,
                leftWing, fold,
                fold, rightWing,
                fold, nose,
            ),
            pointMode = PointMode.Lines,
            color = planeColor,
            strokeWidth = size.width * .065f,
            cap = StrokeCap.Round,
        )

    }

}

/** 预览品牌标记的主题配色。 */
@Preview(showBackground = true)
@Composable
private fun BrandMarkPreview() {

    MaterialTheme {

        BrandMark(modifier = Modifier.size(size = 48.dp))

    }

}
