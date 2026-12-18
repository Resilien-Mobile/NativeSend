package com.baidaidai.nativesend.data.file.gateway

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.fold
import com.github.michaelbull.result.get
import com.github.michaelbull.result.onErr
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class FileGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : FileGateway {
    override suspend fun resolveSharedUris(sharedUris: List<String>): Result<FileSelectionResult, FileError> =
        catchingResult(
            mapError = { error ->
                FileError(
                    message = "无法读取所选文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )
            },
        ) {
            withContext(context = Dispatchers.IO) {
                val errors = mutableListOf<FileError>()
                val files = mutableListOf<SharedFile>()
                sharedUris.forEach { sharedUri ->
                    resolveSharedUri(sharedUri = sharedUri).fold(
                        success = { sharedFile -> files += sharedFile },
                        failure = { fileError -> errors += fileError },
                    )
                }
                if (files.isEmpty() && errors.isNotEmpty()) {
                    Err(
                        error = FileError(
                            message = errors.joinToString(separator = "\n") { it.message },
                            cause = errors.first().cause,
                        ),
                    )
                } else {
                    Ok(
                        value = FileSelectionResult(
                            files = files,
                            errors = errors,
                        ),
                    )
                }
            }
        }.flatten()

    private fun resolveSharedUri(sharedUri: String): Result<SharedFile, FileError> {
        var temporaryFile: File? = null
        return try {
            val uri = Uri.parse(sharedUri)
            val resolver = context.contentResolver
            var name: String? = null
            var size: Long? = null
            resolver
                .query(
                    uri,
                    arrayOf(
                        OpenableColumns.DISPLAY_NAME,
                        OpenableColumns.SIZE,
                    ),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor
                            .getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            .takeIf { it >= 0 }
                            ?.let { name = cursor.getString(it) }
                        cursor
                            .getColumnIndex(OpenableColumns.SIZE)
                            .takeIf { it >= 0 && !cursor.isNull(it) }
                            ?.let { size = cursor.getLong(it) }
                    }
                }
            val actualName =
                name?.takeIf { it.isNotBlank() }
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "文件"
            if (size == null || size!! < 0) {
                size = catchingResult(
                    mapError = { error ->
                        FileError(
                            message = "无法读取文件长度：${error.localizedMessage ?: "未知错误"}",
                            cause = error,
                        )
                    },
                ) {
                    resolver
                        .openAssetFileDescriptor(
                            uri,
                            "r",
                        )?.use { it.length }
                }.get()?.takeIf { it >= 0 }
            }
            var actualUri = uri
            if (size == null) {
                // Materialize providers that cannot expose a length, preserving exact protocol metadata.
                val directory = File(
                    context.cacheDir,
                    "shared",
                ).apply { mkdirs() }
                val target = File(
                    directory,
                    UUID.randomUUID().toString(),
                )
                temporaryFile = target
                resolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { input.copyTo(it) }
                } ?: error("无法读取文件")
                size = target.length()
                actualUri = Uri.fromFile(target)
            }
            Ok(
                value = SharedFile(
                    name = actualName,
                    size = size,
                    mimeType = resolver.getType(uri) ?: "application/octet-stream",
                    uri = actualUri.toString(),
                ),
            )
        } catch (error: Throwable) {
            catchingResult(
                mapError = { cleanupError -> cleanupError },
            ) {
                temporaryFile?.let { file ->
                    check(file.delete() || !file.exists()) { "无法删除临时文件 ${file.name}" }
                }
            }.onErr { cleanupError -> error.addSuppressed(cleanupError) }
            Err(
                error = FileError(
                    message = "无法读取所选文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                ),
            )
        }
    }

    override suspend fun cleanupExpiredSharedFiles(): Result<Unit, FileError> =
        catchingResult(
            mapError = { error ->
                FileError(
                    message = "无法清理临时文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )
            },
        ) {
            withContext(context = Dispatchers.IO) {
                val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
                File(
                    context.cacheDir,
                    "shared",
                ).listFiles()
                    ?.filter { it.lastModified() < cutoff }
                    ?.forEach { file ->
                        check(file.delete() || !file.exists()) { "无法删除临时文件 ${file.name}" }
                    }
                Unit
            }
        }
}
