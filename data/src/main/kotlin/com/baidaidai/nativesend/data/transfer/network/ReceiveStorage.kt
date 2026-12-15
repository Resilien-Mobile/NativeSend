package com.baidaidai.nativesend.data.transfer.network

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.OutputStream

internal fun safeFileName(name: String): String =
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
    ): Destination {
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
            val output =
                try {
                    resolver.openOutputStream(
                        document.uri,
                        "w",
                    ) ?: error("无法写入所选文件夹")
                } catch (error: Exception) {
                    document.delete()
                    throw error
                }
            return Destination(
                uri = document.uri,
                stream = output,
                commit = {},
                delete = {
                    document.delete()
                    Unit
                },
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
            val output =
                try {
                    resolver.openOutputStream(
                        uri,
                        "w",
                    ) ?: error("无法写入下载文件")
                } catch (error: Exception) {
                    resolver.delete(
                        uri,
                        null,
                        null,
                    )
                    throw error
                }
            return Destination(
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
                delete = {
                    resolver.delete(
                        uri,
                        null,
                        null,
                    )
                    Unit
                },
            )
        }
        // Android 9: app-specific Downloads needs no broad storage permission and is exposed via FileProvider.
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
        val output = file.outputStream()
        val uri =
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.files",
                file,
            )
        return Destination(
            uri = uri,
            stream = output,
            commit = {},
            delete = {
                file.delete()
                Unit
            },
        )
    }
}
