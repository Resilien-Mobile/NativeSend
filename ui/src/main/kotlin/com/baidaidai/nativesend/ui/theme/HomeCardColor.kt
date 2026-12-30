package com.baidaidai.nativesend.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * 中控卡片在明亮背景上沿用最浅容器，深色背景上使用高一级的表面色。
 * 直接依据当前配色判断，动态取色和预览均不需要重新读取系统模式。
 *
 * 示例 `Surface(color = MaterialTheme.colorScheme.homeCardColor) { ... }`
 */
val ColorScheme.homeCardColor: Color
    get() = if (surface.luminance() < 0.5f) surfaceContainerHigh else surfaceContainerLowest
