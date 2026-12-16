package com.baidaidai.nativesend.ui.navigation.`interface`

import androidx.annotation.DrawableRes
import androidx.navigation3.runtime.NavKey

interface NativeSendNavigationKey : NavKey {
    val title: String
    @get:DrawableRes
    val iconRes: Int
}
