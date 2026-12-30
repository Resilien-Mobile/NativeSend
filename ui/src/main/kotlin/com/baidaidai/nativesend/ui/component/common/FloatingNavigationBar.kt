/*
 * Adapted from SukiSU Nova's BottomBarMaterial.kt and FloatingNavItem.
 * Upstream: SukiSU-Nova/SukiSU-Nova at 1439545f12bffe0263690ba862139b70ee5f20cf.
 * SPDX-License-Identifier: GPL-3.0-only
 * NativeSend adaptation: slot-based content, two destinations, Material icons and safe insets.
 * Source and license: THIRD_PARTY_NOTICES.md.
 */

package com.baidaidai.nativesend.ui.component.common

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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import com.baidaidai.nativesend.ui.navigation.model.HomeScreenKey
import com.baidaidai.nativesend.ui.navigation.model.SettingScreenKey

/**
 * 绘制带安全区域留白的悬浮导航容器，导航项内容和路由切换由调用方提供。
 *
 * ```kotlin
 * FloatingNavigationBar {
 *     FloatingNavigationBarItem(
 *         isSelected = true,
 *         label = HomeScreenKey.title,
 *         iconRes = HomeScreenKey.iconRes,
 *         onClick = onSelectHome,
 *     )
 * }
 * ```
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
        contentAlignment = Alignment.Center,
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
            )
    ) {

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            shadowElevation = 6.dp,
            modifier = Modifier.widthIn(max = 480.dp)
        ) {

            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
                modifier = Modifier
                    .height(height = 64.dp)
                    .padding(horizontal = 8.dp)
                    .selectableGroup()
            )

        }

    }

}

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
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(height = 128.dp)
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
