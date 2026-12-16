package com.baidaidai.nativesend.ui.navigation.`interface`

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey

interface NativeSendNavigationKey : NavKey {
    val title: String
    val icon: ImageVector
}
