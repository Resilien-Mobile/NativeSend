package com.baidaidai.nativesend.domain.setting.model

enum class ThemeMode {
    System,
    Light,
    Dark,
}

data class AppSettings(
    val alias: String = "NativeSend",
    val themeMode: ThemeMode = ThemeMode.System,
    val isDynamicColorEnabled: Boolean = false,
    val isReceiveEnabled: Boolean = true,
    val isAutoSaveEnabled: Boolean = false,
    val isForegroundServiceEnabled: Boolean = false,
    val isReceiveNotificationEnabled: Boolean = false,
    val isKeepScreenOnEnabled: Boolean = false,
    val saveTreeUri: String? = null,
    val port: Int = 53317,
) {
    val shouldSaveAutomatically: Boolean get() = isAutoSaveEnabled || isForegroundServiceEnabled
}
