package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.util.AtomicFile
import androidx.core.util.readText
import androidx.core.util.writeText
import java.io.File
import java.util.UUID

/**
 * 取得 LocalSend HTTP 模式下的随机设备标识。它只用于设备去重，不能验证发送方身份。
 * 网络引擎首次在 IO 调度器访问时串行初始化，文件不参加备份，避免不同安装共享标识。
 *
 * `getOrCreateLocalDeviceFingerprint(context = applicationContext)`
 *
 * @param context 用于访问当前安装的私有存储。
 * @return 稳定的安装标识。读写失败由调用方的传输错误边界处理。
 */
fun getOrCreateLocalDeviceFingerprint(
    context: Context,
): String {

    val fingerprintFile = AtomicFile(File(context.noBackupFilesDir, "localsend-http-fingerprint"))
    if (fingerprintFile.baseFile.isFile) {

        val savedFingerprint = fingerprintFile.readText()
        if (savedFingerprint.isNotBlank()) return savedFingerprint

    }

    val fingerprint = UUID
        .randomUUID()
        .toString()
    fingerprintFile.writeText(text = fingerprint)
    return fingerprint

}
