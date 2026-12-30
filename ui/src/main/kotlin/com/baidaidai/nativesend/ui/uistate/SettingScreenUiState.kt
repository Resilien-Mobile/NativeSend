package com.baidaidai.nativesend.ui.uistate

/**
 * 仅保存设置页的名称、端口与关于弹窗标记，偏好与错误由独立流承载。
 *
 * @property isAliasDialogVisible 是否显示本机设备名称编辑弹窗。
 * @property isPortDialogVisible 是否显示监听端口编辑弹窗。
 * @property isAboutDialogVisible 是否显示应用版本与协议说明弹窗。
 */
data class SettingScreenUiState(
    val isAliasDialogVisible: Boolean = false,
    val isPortDialogVisible: Boolean = false,
    val isAboutDialogVisible: Boolean = false,
)
