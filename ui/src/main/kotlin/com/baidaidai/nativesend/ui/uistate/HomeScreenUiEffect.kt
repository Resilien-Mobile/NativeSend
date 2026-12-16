package com.baidaidai.nativesend.ui.uistate

sealed interface HomeScreenUiEffect {
    data object PickFiles : HomeScreenUiEffect
    data object PickMedia : HomeScreenUiEffect
    data object RequestNetworkPermission : HomeScreenUiEffect
}
