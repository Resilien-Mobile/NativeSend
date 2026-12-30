package com.baidaidai.nativesend.ui.component.common

import android.net.Uri
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import java.util.Locale

// 保存目录展示
/**
 * 从保存目录 URI 提取适合界面展示的名称，未自选目录时显示默认下载位置。
 *
 * `receiveDirectoryLabel(uri = appSettings.saveTreeUri)`
 *
 * @param uri 已选保存目录的树 URI 字符串；为 null 时使用默认下载目录，路径解码后为空时显示自选文件夹。
 * @return 目录路径的可读名称；未选择时为默认下载位置，解析结果为空时为自选文件夹。
 */
fun receiveDirectoryLabel(
    uri: String?,
): String = uri?.let { treeUri ->

    Uri
        .decode(treeUri.substringAfterLast(delimiter = '/'))
        .substringAfter(delimiter = ':')
        .ifBlank {

            "自选文件夹"

        }

} ?: "下载 / NativeSend"

// 文件容量展示
/**
 * 把字节数格式化为本地化容量文本，负数显示大小未知，大容量选择合适单位。
 *
 * `formatBytes(bytes = transferRecord.totalBytes)`
 *
 * @param bytes 待展示的字节数；负数表示大小未知，非负数按 B、KB、MB 或 GB 格式化。
 * @return 按当前语言环境格式化的容量字符串，或表示大小未知的文案。
 */
fun formatBytes(
    bytes: Long,
): String {

    if (bytes < 0) return "大小未知"
    val kilobyte = 1024L
    val megabyte = kilobyte * 1024
    val gigabyte = megabyte * 1024

    val (unit, divisor) = when {

        bytes < kilobyte -> return "$bytes B"
        bytes < megabyte -> "KB" to kilobyte
        bytes < gigabyte -> "MB" to megabyte
        else -> "GB" to gigabyte

    }
    val sizeInUnit = bytes.toDouble() / divisor
    return String.format(
        Locale.getDefault(),
        if (sizeInUnit >= 100) "%.0f %s" else "%.1f %s",
        sizeInUnit,
        unit,
    )

}

// 传输状态文案
/**
 * 根据传输状态、方向与进度生成界面文案，区分等待发送方上传和等待接收方确认。
 *
 * `transferStatusLabel(transferRecord = transferRecord)`
 *
 * @param transferRecord 包含当前状态、收发方向和进度的记录，用于区分等待阶段与传输百分比。
 * @return 与当前方向、状态和传输进度对应的用户可见文案。
 */
fun transferStatusLabel(
    transferRecord: TransferRecord,
): String = when (transferRecord.status) {

    TransferStatus.Waiting -> {

        if (transferRecord.direction == Direction.Receive) "等待对方发送" else "等待对方确认"

    }
    TransferStatus.Transferring -> "传输中 · ${(transferRecord.progress * 100).toInt()}%"
    TransferStatus.Completed -> "传输完成"
    TransferStatus.Rejected -> "对方已拒绝"
    TransferStatus.Cancelled -> "已取消"
    TransferStatus.Failed -> "传输失败"

}
