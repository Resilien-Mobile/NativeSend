package com.baidaidai.nativesend.ui.uistate

/** Platform work performed by the Activity, leaving screen rendering independent of Android hosts. */
sealed interface UiEffect {
    data object PickFiles : UiEffect
    data object PickMedia : UiEffect
    data object PickDirectory : UiEffect
    data object RequestNetworkPermission : UiEffect
    data object EnableForegroundService : UiEffect
    data object EnableReceiveNotifications : UiEffect
    data class OpenFile(
        val uri: String,
        val mime: String,
    ) : UiEffect
}
