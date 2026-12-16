package com.baidaidai.nativesend.ui.uistate

/** Platform work consumed by NativeSendLayout's host effects, independent of screen rendering. */
sealed interface UiEffect {
    data object PickFiles : UiEffect
    data object PickMedia : UiEffect
    data object PickDirectory : UiEffect
    data object RequestNetworkPermission : UiEffect
    data object EnableForegroundService : UiEffect
    data object EnableReceiveNotifications : UiEffect
    data class OpenFile(
        val uri: String,
        val mimeType: String,
    ) : UiEffect
}
