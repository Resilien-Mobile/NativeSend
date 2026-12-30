package com.baidaidai.nativesend.ui.layout

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

// 本地网络权限定义
const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

// 单项运行时权限查询
/**
 * 查询本地网络运行时权限；未引入该权限的系统版本可直接访问局域网。
 *
 * @param hostActivity 用于查询应用当前局域网授权的宿主 Activity；查询不触发系统授权请求。
 * @return 当前具备局域网授权时为 true；尚无该运行时权限的系统版本直接返回 true。
 */
fun hasLocalNetworkPermission(
    hostActivity: Activity
): Boolean =
    Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(
            hostActivity,
            LOCAL_NETWORK_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED

/**
 * 查询系统通知运行时权限，Android 13 以下无需单独申请。
 *
 * @param hostActivity 用于查询 POST_NOTIFICATIONS 运行时授权的宿主 Activity，不在此检查通知频道开关。
 * @return POST_NOTIFICATIONS 已授权时为 true；Android 13 以下直接返回 true，频道开关需另行检查。
 */
fun hasReceiveNotificationPermission(
    hostActivity: Activity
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
 * @return 尚缺少的运行时权限名称列表；空列表表示无需再次申请。
 */
fun listMissingForegroundServicePermissions(
    hostActivity: Activity
): List<String> = buildList {

    if (!hasLocalNetworkPermission(hostActivity = hostActivity)) add(LOCAL_NETWORK_PERMISSION)
    if (!hasReceiveNotificationPermission(hostActivity = hostActivity)) add(Manifest.permission.POST_NOTIFICATIONS)

}
