package com.baidaidai.nativesend.ui.layout

import android.os.Build
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * 按面板实际露出的比例调整背景。模糊只作用于宿主图层，旧系统仅绘制渐变遮罩。
 *
 * `Modifier.transferSheetBackdrop(scrimColor = MaterialTheme.colorScheme.scrim, expansion = { fraction })`
 *
 * @param scrimColor 当前主题的遮罩色。
 * @param expansion 绘制时读取的展开比例，完全隐藏为 0，完全展开为 1。
 * @return 随拖动和面板收起动画同步变化的宿主修饰符。
 */
fun Modifier.transferSheetBackdrop(
    scrimColor: Color,
    expansion: () -> Float,
): Modifier = this
    .drawWithContent {

        drawContent()
        drawRect(
            color = scrimColor,
            alpha = 0.32f * expansion(),
        )

    }
    .graphicsLayer {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            val radius = 20.dp.toPx() * EaseInOutSine.transform(fraction = expansion())
            renderEffect = if (radius >= 1f) {

                BlurEffect(
                    radiusX = radius,
                    radiusY = radius,
                    edgeTreatment = TileMode.Clamp,
                )

            } else {

                null

            }

        }

    }
