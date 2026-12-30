package com.baidaidai.nativesend.domain.setting.model

// 本机监听配置的输入约束和缺省值
val validListenPorts = 1024..65535
const val DEFAULT_LISTEN_PORT = 53317
const val MAX_DEVICE_ALIAS_LENGTH = 40

/**
 * 设备标识、接收策略及界面偏好的持久化配置。
 *
 * @property alias 对附近设备公告的本机名称，保存前会移除首尾空白并限制长度。
 * @property themeMode 界面保存的系统跟随、亮色或暗色主题选择。
 * @property isDynamicColorEnabled 是否按系统动态配色生成界面色彩。
 * @property isReceiveEnabled 是否允许接收端接受新传输；关闭时不能维持前台接收偏好。
 * @property isAutoSaveEnabled 前台和后台是否跳过接收审批并直接保存内容；关闭时必须由用户接受或拒绝。
 * @property isForegroundServiceEnabled 用户显式启用的持续监听意愿；不改变自动保存偏好，与系统实际服务状态分别记录。
 * @property isReceiveNotificationEnabled 文件、图片或文字成功保存后是否发布系统接收完成通知。
 * @property isKeepScreenOnEnabled 应用界面可见时是否阻止屏幕自动休眠。
 * @property saveTreeUri 用户授权的文档树保存位置；为空时使用应用默认下载目录。
 * @property port 本机 LocalSend 监听端口，保存时要求位于 1024 至 65535。
 * @property isHiddenFromRecents 是否隐藏本应用的最近任务卡片；不改变前台接收服务或自动保存偏好。
 * @property isVpnBypassEnabled 是否允许在检测到 VPN 或 Fake-IP 时尝试 Wi-Fi 直连，默认关闭。
 */
data class AppSettings(
    val alias: String = "NativeSend",
    val themeMode: ThemeMode = ThemeMode.System,
    val isDynamicColorEnabled: Boolean = false,
    val isReceiveEnabled: Boolean = true,
    val isAutoSaveEnabled: Boolean = false,
    val isForegroundServiceEnabled: Boolean = false,
    val isReceiveNotificationEnabled: Boolean = false,
    val isKeepScreenOnEnabled: Boolean = false,
    val saveTreeUri: String? = null,
    val port: Int = DEFAULT_LISTEN_PORT,
    val isHiddenFromRecents: Boolean = false,
    val isVpnBypassEnabled: Boolean = false,
) {

    /** 保存校验与运行时重启使用同一组网络配置，其他偏好可在传输期间独立更新。 */
    val transferNetworkSettings: TransferNetworkSettings
        get() = TransferNetworkSettings(
            port = port,
            isVpnBypassEnabled = isVpnBypassEnabled,
        )

    /** 仅在用户显式开启自动保存时跳过审批，前台服务本身不授权接收。 */
    val shouldSaveAutomatically: Boolean get() = isAutoSaveEnabled

}
