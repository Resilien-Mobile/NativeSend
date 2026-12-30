package com.baidaidai.nativesend.ui.uistate

/** 设置页面和公共设置组件可调用的偏好、授权与弹窗动作。 */
interface SettingScreenActions {

    // 偏好同步
    /**
     * 将新的本机显示名称作为偏好变更提交，保存失败沿页面错误流报告。
     *
     * @param alias 期望显示给附近设备的名称；保存用例会去除首尾空白并限制为 40 字符，空白输入保留原名称。
     */
    fun updateAlias(
        alias: String
    )

    /**
     * 同步接收开关；停用接收时同时关闭前台接收服务偏好。
     *
     * @param isReceiveEnabled 是否允许接收；传 false 时同时保存关闭前台接收服务的偏好。
     */
    fun updateReceiveEnabled(
        isReceiveEnabled: Boolean
    )

    /**
     * 同步独立的自动保存开关，前台与后台都遵循这一显式接收策略。
     *
     * @param isAutoSaveEnabled 是否跳过逐次确认直接保存；前台接收服务开关不改变此偏好。
     */
    fun updateAutoSave(
        isAutoSaveEnabled: Boolean
    )

    /**
     * 启用时请求必要系统授权，停用时直接同步前台接收服务开关。
     *
     * @param isForegroundServiceEnabled 传 true 时先请求缺少的网络与通知权限，回流确认网络可用后启用，通知拒绝不阻止启动；传 false 时直接停用。
     */
    fun updateForegroundServiceEnabled(
        isForegroundServiceEnabled: Boolean
    )

    /**
     * 同步最近任务卡片的显示偏好，实际任务标记由根布局的平台集成维护。
     *
     * @param isHiddenFromRecents 是否从最近任务列表隐藏应用；不改变前台接收服务或自动保存开关。
     */
    fun updateHiddenFromRecents(
        isHiddenFromRecents: Boolean,
    )

    /**
     * 启用时发起通知权限检查，停用时直接保存接收完成通知开关。
     *
     * @param isReceiveNotificationEnabled 传 true 时先检查系统与频道通知授权，具备条件后保存；传 false 时直接关闭接收完成通知。
     */
    fun updateReceiveNotificationsEnabled(
        isReceiveNotificationEnabled: Boolean
    )

    /**
     * 同步界面常亮偏好，实际窗口标记由根布局的平台集成维护。
     *
     * @param isKeepScreenOnEnabled 是否在界面打开时保持屏幕常亮，窗口标记由根布局随后同步。
     */
    fun updateKeepScreenOn(
        isKeepScreenOnEnabled: Boolean
    )

    /** 请求系统目录选择器，用于指定收到文件后的保存位置。 */
    fun chooseReceiveDirectory()

    /**
     * 校验端口范围并阻止活动传输期间的端口切换，通过后同步监听端口偏好。
     *
     * @param port 期望监听端口，必须在 1024–65535 之间；存在等待或传输中的记录时拒绝修改。
     */
    fun updatePort(
        port: Int
    )
    // 页面交互与反馈
    /**
     * 仅切换当前页面对应的弹窗标记，保持互斥显示。
     *
     * @param dialog 用户请求打开的页面输入弹窗类型；对应标记设为 true，其余输入弹窗标记清空。
     */
    fun showDialog(
        dialog: SettingScreenDialog
    )

    /** 清除当前页面的输入弹窗标记，不影响独立的全局错误确认。 */
    fun dismissDialog()

    /** 在用户确认后向页面错误流发送 null，清除根布局持有的错误。 */
    fun clearError()

}
