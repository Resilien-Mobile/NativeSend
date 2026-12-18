package com.baidaidai.nativesend.ui.navigation.`interface`

import androidx.annotation.DrawableRes
import androidx.navigation3.runtime.NavKey

/**
 * 定义底部目的地的标题和图标契约，直接作为 Navigation3 栈中的键。
 *
 * @property title 底栏选中态展示的目的地名称，并为未选中图标提供辅助功能描述。
 * @property iconRes 代表目的地的 drawable 资源 ID，供悬浮导航项绘制。
 */
interface NativeSendNavigationKey : NavKey {

    // 底栏展示信息
    val title: String
    @get:DrawableRes
    val iconRes: Int

}
