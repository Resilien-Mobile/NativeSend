package com.baidaidai.nativesend.data.transfer.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.onErr
import java.io.File
import java.io.OutputStream

fun safeFileName(name: String): String =
    name
        .replace(
            '\\',
            '/',
        ).substringAfterLast('/')
        .replace(
            Regex("[\\p{Cntrl}:*?\"<>|]"),
            "_",
        ).trim()
        .take(220)
        .let {
            if (it.isBlank() || it == "." || it == "..") "file" else it
        }

/** Published only after an exact-length, successful upload. All failure paths remove partial data. */
internal class ReceiveStorage(
    private val context: Context,
) {
    class Destination(
        val uri: Uri,
        val stream: OutputStream,
        val commit: () -> Unit,
        val delete: () -> Unit,
    )

    @Synchronized
    fun create(
        name: String,
        mime: String,
        treeUri: String?,
    ): Result<Destination, TransferError> {
        var outputStream: OutputStream? = null
        var deleteFailedDestination: (() -> Unit)? = null
        return try {
            val resolver = context.contentResolver
            val safeName = safeFileName(name = name)
            if (treeUri != null) {
                val tree =
                    DocumentFile.fromTreeUri(
                        context,
                        Uri.parse(treeUri),
                    )
                        ?: error("保存位置不可用，请重新选择文件夹")
                var candidate = safeName
                var suffix = 1
                while (tree.findFile(candidate) != null) {
                    val stem =
                        safeName.substringBeforeLast(
                            '.',
                            safeName,
                        )
                    val extension =
                        safeName
                            .substringAfterLast(
                                '.',
                                "",
                            ).let { if (it.isBlank()) "" else ".$it" }
                    candidate = "$stem (${suffix++})$extension"
                }
                val document =
                    tree.createFile(
                        mime,
                        candidate,
                    ) ?: error("无法在所选文件夹创建文件")
                val deleteDestination = {
                    document.delete()
                    Unit
                }
                deleteFailedDestination = {
                    check(document.delete() || !document.exists()) { "无法删除未完成的文件" }
                }
                val output = resolver.openOutputStream(
                    document.uri,
                    "w",
                ) ?: error("无法写入所选文件夹")
                outputStream = output
                return Ok(
                    value = Destination(
                        uri = document.uri,
                        stream = output,
                        commit = {},
                        delete = deleteDestination,
                    ),
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values =
                    ContentValues().apply {
                        put(
                            MediaStore.Downloads.DISPLAY_NAME,
                            safeName,
                        )
                        put(
                            MediaStore.Downloads.MIME_TYPE,
                            mime,
                        )
                        put(
                            MediaStore.Downloads.RELATIVE_PATH,
                            "${Environment.DIRECTORY_DOWNLOADS}/NativeSend",
                        )
                        put(
                            MediaStore.Downloads.IS_PENDING,
                            1,
                        )
                    }
                val uri =
                    resolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        values,
                    )
                        ?: error("无法创建下载文件")
                val deleteDestination = {
                    resolver.delete(
                        uri,
                        null,
                        null,
                    )
                    Unit
                }
                deleteFailedDestination = deleteDestination
                val output = resolver.openOutputStream(
                    uri,
                    "w",
                ) ?: error("无法写入下载文件")
                outputStream = output
                return Ok(
                    value = Destination(
                        uri = uri,
                        stream = output,
                        commit = {
                            resolver.update(
                                uri,
                                ContentValues().apply {
                                    put(
                                        MediaStore.Downloads.IS_PENDING,
                                        0,
                                    )
                                },
                                null,
                                null,
                            )
                            Unit
                        },
                        delete = deleteDestination,
                    ),
                )
            }
            // Android 9：通过 FileProvider 暴露应用专属下载目录，无需存储权限。
            val directory =
                File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "NativeSend",
                ).apply { mkdirs() }
            var file =
                File(
                    directory,
                    safeName,
                )
            var suffix = 1
            while (file.exists()) {
                file =
                    File(
                        directory,
                        "${suffix++}-$safeName",
                    )
            }
            deleteFailedDestination = {
                check(file.delete() || !file.exists()) { "无法删除未完成的文件 ${file.name}" }
            }
            val output = file.outputStream()
            outputStream = output
            val uri =
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.files",
                    file,
                )
            Ok(
                value = Destination(
                    uri = uri,
                    stream = output,
                    commit = {},
                    delete = {
                        file.delete()
                        Unit
                    },
                ),
            )
        } catch (error: Throwable) {
            cleanupFailedDestination(error = error) { outputStream?.close() }
            cleanupFailedDestination(error = error) { deleteFailedDestination?.invoke() }
            Err(
                error = TransferError(
                    message = "无法创建接收文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                ),
            )
        }
    }

    // 清理失败附加到领域错误的原始 cause，保留完整失败原因。
    private fun cleanupFailedDestination(
        error: Throwable,
        cleanup: () -> Unit,
    ) {
        catchingResult(
            mapError = { cleanupError -> cleanupError },
        ) {
            cleanup()
        }.onErr { cleanupError -> error.addSuppressed(cleanupError) }
    }
}
