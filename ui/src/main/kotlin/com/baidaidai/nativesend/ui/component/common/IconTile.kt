package com.baidaidai.nativesend.ui.component.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R

/**
 * 使用统一圆角与背景承载图标，containerColor 明确控制容器颜色。
 *
 * ```kotlin
 * IconTile(
 *     iconRes = R.drawable.material_symbols_smartphone,
 *     containerColor = MaterialTheme.colorScheme.primaryContainer,
 *     modifier = Modifier.size(size = 52.dp)
 * )
 * ```
 *
 * @param modifier 容器的位置和尺寸，未指定尺寸时默认 48 dp。
 * @param iconRes 容器中居中展示的装饰性 drawable 资源 ID。
 * @param containerColor 圆角图标容器的背景色，图标本身沿用主题主色。
 */
@Composable
fun IconTile(
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int,
    containerColor: Color,
) {

    Surface(
        shape = RoundedCornerShape(size = 18.dp),
        color = containerColor,
        modifier = modifier.size(size = 48.dp)
    ) {

        Box(contentAlignment = Alignment.Center) {

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(size = 24.dp)
            )

        }

    }

}

/** 预览设备列表使用的手机图标。 */
@Preview(showBackground = true)
@Composable
private fun IconTilePreview() {

    MaterialTheme {

        IconTile(
            iconRes = R.drawable.material_symbols_smartphone,
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        )

    }

}
