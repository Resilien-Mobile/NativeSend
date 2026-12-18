package com.baidaidai.nativesend.domain.setting.model

/**
 * 设备标识、接收策略及界面偏好的持久化配置。
 *
 * @property alias 对附近设备公告的本机名称，保存前会移除首尾空白并限制长度。
 * @property themeMode 界面保存的系统跟随、亮色或暗色主题选择。
 * @property isDynamicColorEnabled 是否按系统动态配色生成界面色彩。
 * @property isReceiveEnabled 是否允许接收端接受新传输；关闭时不能维持前台接收偏好。
 * @property isAutoSaveEnabled 普通运行期间是否跳过接收审批并直接保存文件。
 * @property isForegroundServiceEnabled 用户显式启用的持续接收意愿；启用时强制自动保存，与系统实际服务状态分别记录。
 * @property isReceiveNotificationEnabled 文件、图片或文字成功保存后是否发布系统接收完成通知。
 * @property isKeepScreenOnEnabled 应用界面可见时是否阻止屏幕自动休眠。
 * @property saveTreeUri 用户授权的文档树保存位置；为空时使用应用默认下载目录。
 * @property port 本机 LocalSend 监听端口，保存时要求位于 1024 至 65535。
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
    val port: Int = 53317,
) {

    /** 前台接收服务开启时强制直接保存，否则遵循用户的自动保存偏好。 */
    val shouldSaveAutomatically: Boolean get() = isAutoSaveEnabled || isForegroundServiceEnabled

}
