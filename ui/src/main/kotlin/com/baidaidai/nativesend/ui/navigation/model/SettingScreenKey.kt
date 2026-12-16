package com.baidaidai.nativesend.ui.navigation.model

import androidx.annotation.DrawableRes
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

@Serializable
data object SettingScreenKey : NativeSendNavigationKey {
    override val title: String get() = "设置"
    @get:DrawableRes
    override val iconRes: Int get() = R.drawable.material_symbols_settings
}
