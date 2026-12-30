package com.baidaidai.nativesend.ui.component.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp

/**
 * 展示收发成功标记。调用方在确认整批传输成功后显示组件并提供完成文案。
 * 每次进入组合时播放一次笔画动画，重组时沿用当前进度。
 *
 * ```
 * TransferSuccessCheck()
 * ```
 *
 * @param modifier 完成标记的尺寸与位置，默认与加载指示器等大。
 */
@Composable
fun TransferSuccessCheck(
    modifier: Modifier = Modifier,
) {

    // 预览直接显示终态，运行时按系统动画时长设置播放。
    val isPreview = LocalInspectionMode.current
    val strokeProgress = remember {

        Animatable(initialValue = if (isPreview) 1f else 0f)

    }
    LaunchedEffect(key1 = Unit) {

        strokeProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 460),
        )

    }

    val badgeColor = MaterialTheme.colorScheme.primaryContainer
    val checkColor = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(modifier = modifier.size(size = 84.dp)) {

        drawCircle(color = badgeColor)

        // 短边约占总笔画的三分之一，长边从同一转折点继续绘制。
        val diameter = size.minDimension
        val start = center + Offset(x = -0.24f, y = 0f) * diameter
        val corner = center + Offset(x = -0.08f, y = 0.16f) * diameter
        val end = center + Offset(x = 0.24f, y = -0.16f) * diameter
        val strokeWidth = diameter * 0.08f
        val progress = strokeProgress.value
        val cornerFraction = 1f / 3f
        drawLine(
            color = checkColor,
            start = start,
            end = lerp(
                start = start,
                stop = corner,
                fraction = (progress / cornerFraction).coerceAtMost(maximumValue = 1f),
            ),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        if (progress > cornerFraction) {

            drawLine(
                color = checkColor,
                start = corner,
                end = lerp(
                    start = corner,
                    stop = end,
                    fraction = (progress - cornerFraction) / (1f - cornerFraction),
                ),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )

        }

    }

}

/** 预览动画结束时的完整对勾。 */
@PreviewLightDark
@Composable
private fun TransferSuccessCheckPreview() {

    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {

        TransferSuccessCheck()

    }

}
