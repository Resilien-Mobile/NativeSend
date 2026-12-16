package com.baidaidai.nativesend.ui.uistate

sealed interface SettingScreenUiEffect {
    data object PickDirectory : SettingScreenUiEffect
    data object EnableForegroundService : SettingScreenUiEffect
    data object EnableReceiveNotifications : SettingScreenUiEffect
}
