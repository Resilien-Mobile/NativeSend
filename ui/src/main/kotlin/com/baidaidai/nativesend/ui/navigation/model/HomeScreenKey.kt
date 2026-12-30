package com.baidaidai.nativesend.ui.navigation.model

import androidx.annotation.DrawableRes
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

/**
 * 中控目的地的可序列化导航键及底栏展示信息。
 *
 * @property title 中控目的地显示名称，与页面和底栏文案保持一致。
 * @property iconRes 中控目的地使用的雷达图标资源。
 */
@Serializable
data object HomeScreenKey : NativeSendNavigationKey {

    // 底栏展示信息
    override val title: String get() = "中控"
    @get:DrawableRes
    override val iconRes: Int get() = R.drawable.material_symbols_radar

}
