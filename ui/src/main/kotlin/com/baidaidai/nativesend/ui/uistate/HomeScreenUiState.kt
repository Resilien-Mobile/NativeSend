package com.baidaidai.nativesend.ui.uistate

/**
 * 仅保存中控的刷新、网络授权和输入弹窗标记，内容与错误由独立流承载。
 *
 * @property isRefreshing 是否暂时显示设备搜索进度并禁用刷新按钮。
 * @property hasLocalNetworkPermission 当前系统是否允许访问局域网，决定权限提示和发现入口是否可用。
 * @property isTextDialogVisible 是否显示用于创建文字分享项目的输入弹窗。
 * @property isConnectDialogVisible 是否显示手动设备地址输入弹窗。
 */
data class HomeScreenUiState(
    // 设备发现与授权
    val isRefreshing: Boolean = false,
    val hasLocalNetworkPermission: Boolean = true,
    // 输入弹窗可见性
    val isTextDialogVisible: Boolean = false,
    val isConnectDialogVisible: Boolean = false,
)
