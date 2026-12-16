package com.baidaidai.nativesend.ui.navigation.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.ui.graphics.vector.ImageVector
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

@Serializable
data object ReceiveScreenKey : NativeSendNavigationKey {
    override val title: String get() = "接收"
    override val icon: ImageVector get() = Icons.Outlined.Download
}
