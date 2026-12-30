package com.baidaidai.nativesend.ui.layout

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError

// 本地网络权限定义
const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

/**
 * 将启动时和中控手动授权时的系统异常映射到同一运行时错误。
 *
 * `catchingResult(mapError = ::createNetworkPermissionError) { requestNetworkPermission() }`
 *
 * @param cause 启动授权弹窗或打开系统设置时发生的原始异常。
 * @return 可交由中控错误流展示的授权错误。
 */
fun createNetworkPermissionError(
    cause: Throwable,
): RuntimeError = RuntimeError(
    title = "本地网络授权失败",
    message = cause.localizedMessage ?: "无法申请本地网络权限，请在系统设置中检查权限",
    cause = cause,
)

// 单项运行时权限查询
/**
 * 查询系统通知运行时权限，Android 13 以下无需单独申请。
 *
 * @param hostActivity 用于查询 POST_NOTIFICATIONS 运行时授权的宿主 Activity，不在此检查通知频道开关。
 * @return POST_NOTIFICATIONS 已授权时为 true；Android 13 以下直接返回 true，频道开关需另行检查。
 */
fun hasReceiveNotificationPermission(
    hostActivity: Activity,
): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(
            hostActivity,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED

// 前台接收授权汇总
/**
 * 列出启动前台接收时尚未取得的网络与通知权限，供根布局一次性发起系统申请。
 *
 * @param hostActivity 用于检查启动前台接收拟申请的网络与通知授权的宿主 Activity。
 * @param hasLocalNetworkPermission 由运行时查询的当前网络授权。
 * @return 尚缺少的运行时权限名称列表；空列表表示无需再次申请。
 */
fun listMissingForegroundServicePermissions(
    hostActivity: Activity,
    hasLocalNetworkPermission: Boolean,
): List<String> = buildList {

    if (!hasLocalNetworkPermission) add(LOCAL_NETWORK_PERMISSION)
    if (!hasReceiveNotificationPermission(hostActivity = hostActivity)) add(Manifest.permission.POST_NOTIFICATIONS)

}
