package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R

@Composable
fun BrandMark(modifier: Modifier) {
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

@Composable
fun RadarGraphic(
    modifier: Modifier,
    active: Boolean,
) {
    val primary = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.primary.copy(alpha = if (active) 0.15f else 0.07f)
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            drawCircle(
                color = ring,
                radius = radius * .94f,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = ring,
                radius = radius * .70f,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = ring,
                radius = radius * .46f,
                style = Stroke(width = 1.dp.toPx()),
            )
            if (active) {
                drawCircle(
                    color = primary,
                    radius = 4.dp.toPx(),
                    center = Offset(
                        x = size.width * .81f,
                        y = size.height * .27f,
                    ),
                )
                drawCircle(
                    color = primary.copy(alpha = .4f),
                    radius = 3.dp.toPx(),
                    center = Offset(
                        x = size.width * .20f,
                        y = size.height * .69f,
                    ),
                )
            }
        }
        Surface(
            modifier = Modifier.size(size = 55.dp),
            shape = RoundedCornerShape(size = 19.dp),
            color = MaterialTheme.colorScheme.primary,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(
                        id = if (active) R.drawable.material_symbols_near_me else R.drawable.material_symbols_wifi_off,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(size = 27.dp),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}
