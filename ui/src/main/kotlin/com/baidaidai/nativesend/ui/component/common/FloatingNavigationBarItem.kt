/*
 * Adapted from SukiSU Nova's BottomBarMaterial.kt and FloatingNavItem.
 * Upstream: SukiSU-Nova/SukiSU-Nova at 1439545f12bffe0263690ba862139b70ee5f20cf.
 * SPDX-License-Identifier: GPL-3.0-only
 * NativeSend adaptation: slot-based content, two destinations, Material icons and safe insets.
 * Source and license: THIRD_PARTY_NOTICES.md.
 */

package com.baidaidai.nativesend.ui.component.common

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.navigation.model.HomeScreenKey

/**
 * 绘制可选择的导航项，选中时展开标签，并向辅助功能提供 Tab 语义。
 *
 * ```kotlin
 * FloatingNavigationBarItem(
 *     isSelected = isHomeSelected,
 *     label = HomeScreenKey.title,
 *     iconRes = HomeScreenKey.iconRes,
 *     onClick = onSelectHome,
 * )
 * ```
 *
 * @param modifier 应用到该导航项可选中区域的布局与外观修饰符。
 * @param isSelected 当前目的地是否选中，控制高亮色与标签展开动画。
 * @param label 选中时显示的目的地名称，未选中时作为图标的辅助功能描述。
 * @param iconRes 该目的地的 drawable 图标资源 ID。
 * @param onClick 用户点击导航项时触发，由根布局处理重复点击与同级栈清理。
 */
@Composable
fun FloatingNavigationBarItem(
    modifier: Modifier = Modifier,
    isSelected: Boolean,
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
) {

    // 导航项颜色
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {

            MaterialTheme.colorScheme.primary

        } else {

            MaterialTheme.colorScheme.surfaceContainerHighest

        },
        label = "floatingNavigationItemContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (isSelected) {

            MaterialTheme.colorScheme.onPrimary

        } else {

            MaterialTheme.colorScheme.onSurfaceVariant

        },
        label = "floatingNavigationItemContent",
    )

    // 导航项渲染
    CompositionLocalProvider(LocalContentColor provides contentColor) {

        Row(
            horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
                .height(height = 48.dp)
                .clip(shape = CircleShape)
                .background(color = containerColor)
                .selectable(
                    selected = isSelected,
                    onClick = onClick,
                    role = Role.Tab,
                )
                .animateContentSize()
                .padding(horizontal = if (isSelected) 16.dp else 12.dp)
        ) {

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = if (isSelected) null else label,
            )
            AnimatedVisibility(
                visible = isSelected,
                enter = fadeIn() + expandHorizontally(),
                exit = fadeOut() + shrinkHorizontally(),
            ) {

                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

            }

        }

    }

}

/** 预览选中项的图标与文字。 */
@Preview(showBackground = true)
@Composable
private fun FloatingNavigationBarItemPreview() {

    MaterialTheme {

        FloatingNavigationBarItem(
            isSelected = true,
            label = HomeScreenKey.title,
            iconRes = HomeScreenKey.iconRes,
            onClick = {},
        )

    }

}
