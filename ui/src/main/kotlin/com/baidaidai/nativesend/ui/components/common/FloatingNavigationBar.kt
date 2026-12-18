/*
 * Adapted from SukiSU Nova's BottomBarMaterial.kt and FloatingNavItem.
 * Upstream: SukiSU-Nova/SukiSU-Nova at 1439545f12bffe0263690ba862139b70ee5f20cf.
 * SPDX-License-Identifier: GPL-3.0-only
 * NativeSend adaptation: slot-based content, two destinations, Material icons and safe insets.
 * Source and license: THIRD_PARTY_NOTICES.md.
 */

package com.baidaidai.nativesend.ui.components.common

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import com.baidaidai.nativesend.ui.navigation.model.HomeScreenKey
import com.baidaidai.nativesend.ui.navigation.model.SettingScreenKey

// 悬浮导航容器
/**
 * 绘制带安全区域留白的悬浮导航容器，导航项内容和路由切换由调用方提供。
 *
 * @param modifier 应用到整行定位容器的修饰符；容器还会消费水平与底部安全区并将导航胶囊居中。
 * @param content 在导航胶囊 RowScope 内组合的目的地项目，路由选择与去重由调用方处理。
 */
@Composable
fun FloatingNavigationBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                insets = WindowInsets.safeDrawing.only(
                    sides = WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                ),
            )
            .padding(
                horizontal = 24.dp,
                vertical = 12.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {

        Surface(
            modifier = Modifier.widthIn(max = 480.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 6.dp,
        ) {

            Row(
                modifier = Modifier
                    .height(height = 64.dp)
                    .padding(horizontal = 8.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )

        }

    }

}

// 目的地选中状态与交互
/**
 * 绘制可选择的导航项，选中时展开标签，并向辅助功能提供 Tab 语义。
 *
 * @param isSelected 当前目的地是否选中，控制高亮色与标签展开动画。
 * @param label 选中时显示的目的地名称，未选中时作为图标的辅助功能描述。
 * @param iconRes 该目的地的 drawable 图标资源 ID。
 * @param onClick 用户点击导航项时触发，由根布局处理重复点击与同级栈清理。
 * @param modifier 应用到该导航项可选中区域的布局与外观修饰符。
 */
@Composable
fun FloatingNavigationBarItem(
    isSelected: Boolean,
    label: String,
    @DrawableRes iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
                .padding(horizontal = if (isSelected) 16.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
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

// 独立外观预览
/** 提供亮暗主题下可交互的双目的地导航预览，便于独立调整悬浮栏外观。 */
@PreviewLightDark
@Composable
private fun FloatingNavigationBarPreview() {

    // 预览导航状态
    val navigationKeys = listOf(
        HomeScreenKey,
        SettingScreenKey,
    )
    var currentNavigationKey by remember {

        mutableStateOf<NativeSendNavigationKey>(value = HomeScreenKey)

    }

    // 预览主题与布局
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {

        Surface(color = MaterialTheme.colorScheme.background) {

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height = 128.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {

                FloatingNavigationBar {

                    navigationKeys.forEach { nativeSendNavigationKey ->

                        FloatingNavigationBarItem(
                            isSelected = currentNavigationKey == nativeSendNavigationKey,
                            label = nativeSendNavigationKey.title,
                            iconRes = nativeSendNavigationKey.iconRes,
                            onClick = {

                                currentNavigationKey = nativeSendNavigationKey

                            },
                        )

                    }

                }

            }

        }

    }

}
