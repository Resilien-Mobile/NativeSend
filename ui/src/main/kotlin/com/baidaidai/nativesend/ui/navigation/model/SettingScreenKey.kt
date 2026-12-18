package com.baidaidai.nativesend.ui.navigation.model

import androidx.annotation.DrawableRes
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

/**
 * 设置目的地的可序列化导航键及底栏展示信息。
 *
 * @property title 设置目的地显示名称，供底栏标签与辅助功能使用。
 * @property iconRes 设置目的地使用的齿轮图标资源。
 */
@Serializable
data object SettingScreenKey : NativeSendNavigationKey {

    // 底栏展示信息
    override val title: String get() = "设置"
    @get:DrawableRes
    override val iconRes: Int get() = R.drawable.material_symbols_settings

}
