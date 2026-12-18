package com.baidaidai.nativesend.ui.navigation.model

import androidx.annotation.DrawableRes
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeScreenKey : NativeSendNavigationKey {
    override val title: String get() = "中控"
    @get:DrawableRes
    override val iconRes: Int get() = R.drawable.material_symbols_radar
}
