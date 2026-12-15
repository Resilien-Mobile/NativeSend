package com.baidaidai.nativesend.ui.navigation.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import com.baidaidai.nativesend.ui.uistate.AppTab

internal val AppTab.title: String get() = when (this) {
    AppTab.Send -> "发送"
    AppTab.Receive -> "接收"
    AppTab.History -> "记录"
    AppTab.Settings -> "设置"
}

internal val AppTab.icon: ImageVector get() = when (this) {
    AppTab.Send -> Icons.AutoMirrored.Outlined.Send
    AppTab.Receive -> Icons.Outlined.Download
    AppTab.History -> Icons.Outlined.History
    AppTab.Settings -> Icons.Outlined.Settings
}

internal fun AppTab.toNavigationKey(): NativeSendNavigationKey = when (this) {
    AppTab.Send -> SendScreenKey
    AppTab.Receive -> ReceiveScreenKey
    AppTab.History -> HistoryScreenKey
    AppTab.Settings -> SettingScreenKey
}

internal fun NativeSendNavigationKey.toAppTab(): AppTab = when (this) {
    SendScreenKey -> AppTab.Send
    ReceiveScreenKey -> AppTab.Receive
    HistoryScreenKey -> AppTab.History
    SettingScreenKey -> AppTab.Settings
    else -> AppTab.Send
}
