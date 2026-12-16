package com.baidaidai.nativesend.ui.navigation.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.ui.graphics.vector.ImageVector
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

@Serializable
data object SendScreenKey : NativeSendNavigationKey {
    override val title: String get() = "发送"
    override val icon: ImageVector get() = Icons.AutoMirrored.Outlined.Send
}
