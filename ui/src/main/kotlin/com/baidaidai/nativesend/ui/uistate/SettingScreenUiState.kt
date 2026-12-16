package com.baidaidai.nativesend.ui.uistate

enum class SettingScreenDialog {
    Alias,
    Port,
    About,
}

data class SettingScreenUiState(
    val isAliasDialogVisible: Boolean = false,
    val isPortDialogVisible: Boolean = false,
    val isAboutDialogVisible: Boolean = false,
)
