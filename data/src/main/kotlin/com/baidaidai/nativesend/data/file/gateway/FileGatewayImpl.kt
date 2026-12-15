package com.baidaidai.nativesend.data.file.gateway

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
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
    override suspend fun prepareSharedFiles(uris: List<String>): FileSelectionResult =
        withContext(Dispatchers.IO) {
            val errors = mutableListOf<String>()
            val files =
                uris.mapNotNull { value ->
                    runCatching { prepareSharedFile(uri = Uri.parse(value)) }
                        .onFailure { errors += "无法读取所选文件：${it.localizedMessage}" }
                        .getOrNull()
                }
            FileSelectionResult(
                files = files,
                errors = errors,
            )
        }

    private fun prepareSharedFile(uri: Uri): SharedFile {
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
            size =
                runCatching {
                    resolver
                        .openAssetFileDescriptor(
                            uri,
                            "r",
                        )?.use { it.length }
                }.getOrNull()?.takeIf { it >= 0 }
        }
        var actualUri = uri
        if (size == null) {
            // Materialize providers that cannot expose a length, preserving exact protocol metadata.
            val directory =
                File(
                    context.cacheDir,
                    "shared",
                ).apply { mkdirs() }
            val target =
                File(
                    directory,
                    UUID.randomUUID().toString(),
                )
            try {
                resolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { input.copyTo(it) }
                } ?: error("无法读取文件")
                size = target.length()
                actualUri = Uri.fromFile(target)
            } catch (error: Exception) {
                target.delete()
                throw error
            }
        }
        return SharedFile(
            name = actualName,
            size = size!!,
            mimeType = resolver.getType(uri) ?: "application/octet-stream",
            uri = actualUri.toString(),
        )
    }

    override suspend fun cleanupExpiredSharedFiles(): Unit =
        withContext(Dispatchers.IO) {
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            File(
                context.cacheDir,
                "shared",
            ).listFiles()
                ?.filter { it.lastModified() < cutoff }
                ?.forEach { it.delete() }
            Unit
        }
}
