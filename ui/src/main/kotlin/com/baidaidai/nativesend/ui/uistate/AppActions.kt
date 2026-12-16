package com.baidaidai.nativesend.ui.uistate

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.ThemeMode

/** User events consumed by the screen ViewModel; platform effects are delivered separately. */
interface AppActions {
    fun selectTab(appTab: AppTab)
    fun pickFiles()
    fun pickMedia()
    fun addText(text: String)
    fun removeFile(id: String)
    fun clearSelection()
    fun send(
        peer: Peer,
        pin: String? = null,
    )
    fun refresh()
    fun connect(address: String)
    fun respondToRequest(
        id: String,
        accept: Boolean,
    )
    fun cancelTransfer(id: String)
    fun clearHistory()
    fun updateAlias(alias: String)
    fun updateTheme(mode: ThemeMode)
    fun updateDynamicColors(enabled: Boolean)
    fun updateReceiveEnabled(enabled: Boolean)
    fun updateAutoSave(enabled: Boolean)
    fun updateForegroundServiceEnabled(enabled: Boolean)
    fun updateReceiveNotificationsEnabled(enabled: Boolean)
    fun updateKeepScreenOn(enabled: Boolean)
    fun chooseSaveFolder()
    fun updatePort(port: Int)
    fun dismissMessage()
    fun openFile(
        uri: String,
        mimeType: String,
    )
    fun requestNetworkPermission()
}
