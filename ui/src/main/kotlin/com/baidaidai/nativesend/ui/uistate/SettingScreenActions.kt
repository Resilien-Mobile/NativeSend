package com.baidaidai.nativesend.ui.uistate

interface SettingScreenActions {
    // 偏好同步
    fun updateAlias(alias: String)
    fun updateReceiveEnabled(enabled: Boolean)
    fun updateAutoSave(enabled: Boolean)
    fun updateForegroundServiceEnabled(enabled: Boolean)
    fun updateReceiveNotificationsEnabled(enabled: Boolean)
    fun updateKeepScreenOn(enabled: Boolean)
    fun chooseSaveFolder()
    fun updatePort(port: Int)
    // 页面交互与反馈
    fun showDialog(dialog: SettingScreenDialog)
    fun dismissDialog()
    fun dismissError()
}
