package com.baidaidai.nativesend.data.notification.gateway

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 查询指定已注册通知频道的系统授权、应用开关和频道分组，不发起权限请求。
 *
 * @param context 提供系统通知授权和应用通知状态查询的应用 Context。
 * @param notificationManager 频道所属的系统通知管理器。
 * @param channelId 已经注册的目标频道；频道不存在属于配置错误，由调用方的领域结果边界接管。
 * @return 系统、应用、频道及分组均允许通知时为 true；任一正常关闭时为 false。
 */
fun canPostNotificationChannel(
    context: Context,
    notificationManager: NotificationManager,
    channelId: String,
): Boolean {

    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) != PackageManager.PERMISSION_GRANTED
    ) {

        return false

    }
    if (!NotificationManagerCompat
            .from(context)
            .areNotificationsEnabled()) {

        return false

    }
    val notificationChannel = requireNotNull(value = notificationManager.getNotificationChannel(channelId)) {

        "无法创建通知频道"

    }
    if (notificationChannel.importance == NotificationManager.IMPORTANCE_NONE) return false
    val notificationChannelGroupId = notificationChannel.group
    return notificationChannelGroupId == null || notificationManager
        .getNotificationChannelGroup(notificationChannelGroupId)
        ?.isBlocked != true

}
