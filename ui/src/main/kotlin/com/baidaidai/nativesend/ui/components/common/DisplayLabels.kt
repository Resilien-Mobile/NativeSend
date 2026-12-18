package com.baidaidai.nativesend.ui.components.common

import java.util.Locale

// 保存目录展示
/**
 * 从保存目录 URI 提取适合界面展示的名称，未自选目录时显示默认下载位置。
 *
 * @param uri 已选保存目录的树 URI 字符串；为 null 时使用默认下载目录，路径解码后为空时显示自选文件夹。
 * @return 目录路径的可读名称；未选择时为默认下载位置，解析结果为空时为自选文件夹。
 */
fun receiveDirectoryLabel(
    uri: String?
): String = uri?.let {

    android.net.Uri
        .decode(it.substringAfterLast(delimiter = '/'))
        .substringAfter(delimiter = ':')
        .ifBlank {

            "自选文件夹"

        }

} ?: "下载 / NativeSend"

// 文件容量展示
/**
 * 把字节数格式化为本地化容量文本，负数显示大小未知，大容量选择合适单位。
 *
 * @param bytes 待展示的字节数；负数表示大小未知，非负数按 B、KB、MB 或 GB 格式化。
 * @return 按当前语言环境格式化的容量字符串，或表示大小未知的文案。
 */
fun formatBytes(
    bytes: Long
): String {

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
