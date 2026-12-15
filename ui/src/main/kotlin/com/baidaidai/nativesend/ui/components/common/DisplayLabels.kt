package com.baidaidai.nativesend.ui.components.common

import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import java.util.Locale

internal fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.System -> "跟随系统"
    ThemeMode.Light -> "浅色"
    ThemeMode.Dark -> "深色"
}

internal fun folderLabel(uri: String?): String = uri?.let {
    android.net.Uri.decode(it.substringAfterLast(delimiter = '/'))
        .substringAfter(delimiter = ':')
        .ifBlank { "自选文件夹" }
} ?: "下载 / NativeSend"

internal fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "大小未知"
    if (bytes < 1024) return "$bytes B"
    val unit = when {
        bytes < 1024L * 1024 -> "KB"
        bytes < 1024L * 1024 * 1024 -> "MB"
        else -> "GB"
    }
    val divisor = when (unit) {
        "KB" -> 1024.0
        "MB" -> 1024.0 * 1024
        else -> 1024.0 * 1024 * 1024
    }
    return String.format(
        Locale.getDefault(),
        if (bytes / divisor >= 100) "%.0f %s" else "%.1f %s",
        bytes / divisor,
        unit,
    )
}
