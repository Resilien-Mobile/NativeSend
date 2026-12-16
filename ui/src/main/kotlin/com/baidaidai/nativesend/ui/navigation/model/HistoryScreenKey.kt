package com.baidaidai.nativesend.ui.navigation.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.ui.graphics.vector.ImageVector
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import kotlinx.serialization.Serializable

@Serializable
data object HistoryScreenKey : NativeSendNavigationKey {
    override val title: String get() = "记录"
    override val icon: ImageVector get() = Icons.Outlined.History
}
