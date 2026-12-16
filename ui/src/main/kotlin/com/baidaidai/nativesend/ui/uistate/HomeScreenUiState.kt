package com.baidaidai.nativesend.ui.uistate

enum class HomeScreenDialog {
    Text,
    Connect,
}

data class HomeScreenUiState(
    val isRefreshing: Boolean = false,
    val hasNetworkPermission: Boolean = true,
    val isTextDialogVisible: Boolean = false,
    val isConnectDialogVisible: Boolean = false,
)
