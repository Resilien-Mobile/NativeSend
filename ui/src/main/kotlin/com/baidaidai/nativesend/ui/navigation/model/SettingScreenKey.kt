package com.baidaidai.nativesend.ui.navigation.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

@Serializable
data object SettingScreenKey : NativeSendNavigationKey {
    override val title: String get() = "设置"
    override val icon: ImageVector get() = Icons.Outlined.Settings
}
