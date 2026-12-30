package com.baidaidai.nativesend.data.file.gateway

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.baidaidai.nativesend.core.di.IoDispatcher
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.file.model.MAX_RECEIVED_CHARACTERS_BYTES
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.fold
import com.github.michaelbull.result.get
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 解析 Android 共享 URI、读取已保存文字并管理临时缓存，向应用层返回文件领域结果。
 *
 * @property ioDispatcher 内容提供者查询与文件读写的调度器。
 * @property context 应用级 Context，用于访问 ContentResolver、共享内容授权和仅属于应用的临时缓存目录。
 */
@Singleton
class FileGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : FileGateway {

    // 缓存仅用于来源未声明长度的共享项。
    private val sharedCacheDirectory: File
        get() = File(context.cacheDir, "shared")

    // 系统共享内容解析

    /**
     * 批量解析共享 URI，保留可读取文件及逐项领域错误；全部失败时返回合并后的文件错误。
     *
     * @param sharedUris 系统分享或选择器提供的 URI 字符串，调用时须仍具有读取授权；按列表顺序逐项尝试。
     * @return 至少一项成功时返回可发送文件和失败项列表；全部失败时合并为文件领域错误，空输入返回空的成功结果。
     */
    override suspend fun resolveSharedUris(
        sharedUris: List<String>
    ): Result<FileSelectionResult, FileError> =
        catchingResult(
            mapError = { error ->

                FileError(
                    message = "无法读取所选文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )

            },
        ) {

            withContext(context = ioDispatcher) {

                val errors = mutableListOf<FileError>()
                val files = mutableListOf<SharedFile>()
                sharedUris.forEach { sharedUri ->

                    currentCoroutineContext()
                        .ensureActive()

                    resolveSharedUri(sharedUri = sharedUri)
                        .fold(
                            success = { sharedFile ->

                                files += sharedFile

                            },
                            failure = { fileError ->

                                errors += fileError

                            },
                        )

                }
                if (files.isEmpty() && errors.isNotEmpty()) {

                    Err(
                        error = FileError(
                            message = errors.joinToString(separator = "\n") {

                                it.message

                            },
                            cause = errors
                                .first()
                                .cause,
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

        }
            .flatten()

    /**
     * 读取共享文件的名称、大小和类型；无法获知长度时先缓存内容，失败时删除本次生成的缓存文件。
     *
     * @param sharedUri 单个具有读取授权的内容 URI；无法获知长度时会读取全部内容到应用共享缓存，并改用缓存文件 URI。
     * @return 包含名称、可靠长度、类型和可读 URI 的共享项；解析、读取或缓存失败返回文件领域错误，清理失败附加到原始原因。
     */
    private suspend fun resolveSharedUri(
        sharedUri: String,
    ): Result<SharedFile, FileError> = catchingResult(
        mapError = { cause ->

            FileError(
                message = "无法读取所选文件：${cause.localizedMessage ?: "未知错误"}",
                cause = cause,
            )

        },
    ) {

        // 对系统提供的列做可空读取，部分文档提供者不返回长度或名称。
        val contentUri = Uri.parse(sharedUri)
        val contentResolver = context.contentResolver
        var displayName: String? = null
        var declaredSize: Long? = null
        contentResolver
            .query(
                contentUri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )
            ?.use { cursor ->

                if (!cursor.moveToFirst()) return@use
                val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameColumn >= 0) displayName = cursor.getString(nameColumn)
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {

                    declaredSize = cursor.getLong(sizeColumn)

                }

            }

        val fileName = displayName?.takeIf { it.isNotBlank() }
            ?: contentUri.lastPathSegment?.substringAfterLast('/')
            ?: "文件"
        val mimeType = contentResolver.getType(contentUri) ?: "application/octet-stream"
        val fileSize = declaredSize?.takeIf { it >= 0 } ?: findSharedFileSize(contentUri = contentUri)
        if (fileSize == null) {

            cacheSharedFile(
                contentUri = contentUri,
                fileName = fileName,
                mimeType = mimeType,
            )

        } else {

            SharedFile(
                name = fileName,
                size = fileSize,
                mimeType = mimeType,
                uri = sharedUri,
            )

        }

    }

    /**
     * 在元数据不含长度时尝试从描述符读取长度，流式提供者可能只支持输入流。
     *
     * @param contentUri 当前仍有读取权限的源地址。
     * @return 非负字节数。未知长度或提供者不支持描述符时交给缓存路径读取实际字节。
     */
    private fun findSharedFileSize(
        contentUri: Uri,
    ): Long? = catchingResult(mapError = { cause -> cause }) {

        context.contentResolver
            .openAssetFileDescriptor(contentUri, "r")
            ?.use { descriptor -> descriptor.length }

    }
        .get()
        ?.takeIf { length -> length >= 0 }

    /**
     * 为未知长度的内容建立本地副本，成功后由过期缓存清理策略接管。
     *
     * @param contentUri 原始可读地址。
     * @param fileName 提供给接收端的原始名称，不用作本地路径。
     * @param mimeType 来源声明的媒体类型。
     * @return 包含实测长度的共享项。取消或写入失败时删除未完成的副本，清理失败附加到原始异常。
     */
    private suspend fun cacheSharedFile(
        contentUri: Uri,
        fileName: String,
        mimeType: String,
    ): SharedFile {

        val cacheDirectory = sharedCacheDirectory
        check(cacheDirectory.mkdirs() || cacheDirectory.isDirectory) { "无法创建共享缓存目录" }
        val temporaryFile = File.createTempFile("share-", null, cacheDirectory)
        var isCacheComplete = false
        val incompleteFileCleanup = Closeable {

            if (!isCacheComplete) deleteSharedCacheFile(cachedFile = temporaryFile)

        }

        return incompleteFileCleanup.use {

            val source = checkNotNull(context.contentResolver.openInputStream(contentUri)) { "无法读取文件" }
            source.use { inputStream ->

                temporaryFile
                    .outputStream()
                    .use { outputStream ->

                        val buffer = ByteArray(size = DEFAULT_BUFFER_SIZE)
                        while (true) {

                            currentCoroutineContext()
                                .ensureActive()
                            val bytesRead = inputStream.read(buffer)
                            if (bytesRead < 0) break
                            outputStream.write(buffer, 0, bytesRead)

                        }

                    }

            }

            currentCoroutineContext()
                .ensureActive()
            val cachedFile = SharedFile(
                name = fileName,
                size = temporaryFile.length(),
                mimeType = mimeType,
                uri = Uri
                    .fromFile(temporaryFile)
                    .toString(),
            )
            isCacheComplete = true
            cachedFile

        }

    }

    // 已保存接收文字读取

    /**
     * 在 IO 调度器完整读取已保存文字，按实际流长度限制内存并严格验证 UTF-8，不依赖文件声明大小。
     *
     * @param receivedFileUri 已提交保存的本机文件 URI，ContentResolver 必须能够取得可读内容流。
     * @return 不超过 256 KiB 的完整原文；超限直接返回错误，读取、关闭或 UTF-8 解码异常保留原因为文件领域错误。
     */
    override suspend fun readReceivedCharacters(
        receivedFileUri: String,
    ): Result<String, FileError> = catchingResult(
        mapError = { error ->

            FileError(
                title = "无法读取收到的文本",
                message = "无法完整读取文本，文件可能不可读或不是有效的 UTF-8 文本：${error.localizedMessage ?: "未知错误"}",
                cause = error,
            )

        },
    ) {

        withContext(context = ioDispatcher) {

            val receivedFileInputStream = context.contentResolver.openInputStream(Uri.parse(receivedFileUri))
                ?: return@withContext Err(
                    error = FileError(
                        title = "无法读取收到的文本",
                        message = "无法打开已保存的文本文件，请检查保存位置和读取授权",
                    ),
                )
            receivedFileInputStream.use { contentInputStream ->

                val charactersOutputStream = ByteArrayOutputStream()
                val readBuffer = ByteArray(size = 8 * 1024)
                var actualBytesRead = 0
                while (true) {

                    // 只多读取一个探测字节，区分完整的边界大小正文与超限文件。
                    val maximumReadCount = minOf(readBuffer.size, MAX_RECEIVED_CHARACTERS_BYTES - actualBytesRead + 1)
                    var readCount = contentInputStream.read(readBuffer, 0, maximumReadCount)
                    if (readCount < 0) break
                    if (readCount == 0) {

                        val nextByte = contentInputStream.read()
                        if (nextByte < 0) break
                        readBuffer[0] = nextByte.toByte()
                        readCount = 1

                    }
                    actualBytesRead += readCount
                    if (actualBytesRead > MAX_RECEIVED_CHARACTERS_BYTES) {

                        return@use Err(
                            error = FileError(
                                title = "文本过大，无法直接复制",
                                message = "文本已保存，但实际内容超过前台复制的 256 KiB 限制，请打开原文件。不会截断正文。",
                            ),
                        )

                    }
                    charactersOutputStream.write(readBuffer, 0, readCount)

                }
                val completeCharacters = Charsets.UTF_8
                    .newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(charactersOutputStream.toByteArray()))
                    .toString()
                Ok(value = completeCharacters)

            }

        }

    }
        .flatten()

    // 共享缓存过期清理

    /**
     * 在 IO 调度器清理过期共享缓存；删除失败保留原始原因并返回文件领域错误。
     *
     * @return 清理早于当前时间 24 小时的共享缓存的结果；删除失败返回文件领域错误，不删除仍未过期的缓存。
     */
    override suspend fun cleanupExpiredSharedFiles(): Result<Unit, FileError> =
        catchingResult(
            mapError = { error ->

                FileError(
                    message = "无法清理临时文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )

            },
        ) {

            withContext(context = ioDispatcher) {

                val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
                val cacheDirectory = sharedCacheDirectory
                if (!cacheDirectory.exists()) return@withContext
                val cachedFiles = checkNotNull(cacheDirectory.listFiles()) { "无法读取共享缓存目录" }
                cachedFiles.forEach { cachedFile ->

                    currentCoroutineContext()
                        .ensureActive()
                    if (cachedFile.lastModified() < cutoff) deleteSharedCacheFile(cachedFile = cachedFile)

                }

            }

        }

    /**
     * 删除过期或未完成的缓存，文件已经移除时无需重试。
     *
     * @param cachedFile 应用共享缓存目录中独立分配的临时文件。
     */
    private fun deleteSharedCacheFile(
        cachedFile: File,
    ) {

        check(cachedFile.delete() || !cachedFile.exists()) { "无法删除临时文件 ${cachedFile.name}" }

    }

}
