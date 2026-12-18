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

/**
 * 解析 Android 共享 URI 并管理必要的临时缓存，向应用层返回文件领域结果。
 *
 * @property context 应用级 Context，用于访问 ContentResolver、共享内容授权和仅属于应用的临时缓存目录。
 */
@Singleton
class FileGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : FileGateway {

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

            withContext(context = Dispatchers.IO) {

                val errors = mutableListOf<FileError>()
                val files = mutableListOf<SharedFile>()
                sharedUris.forEach { sharedUri ->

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
    private fun resolveSharedUri(
        sharedUri: String
    ): Result<SharedFile, FileError> {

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
                )
                ?.use { cursor ->

                    if (cursor.moveToFirst()) {

                        cursor
                            .getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            .takeIf {

                                it >= 0

                            }
                            ?.let {

                                name = cursor.getString(it)

                            }
                        cursor
                            .getColumnIndex(OpenableColumns.SIZE)
                            .takeIf {

                                it >= 0 && !cursor.isNull(it)

                            }
                            ?.let {

                                size = cursor.getLong(it)

                            }

                    }

                }
            val actualName =
                name?.takeIf {

                    it.isNotBlank()

                }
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
                        )
                        ?.use {

                            it.length

                        }

                }
                    .get()
                    ?.takeIf {

                        it >= 0

                    }

            }
            var actualUri = uri
            if (size == null) {

                // 无法提供长度的内容先写入缓存，保证传输协商的字节长度准确。
                val directory = File(
                    context.cacheDir,
                    "shared",
                )
                    .apply {

                        mkdirs()

                    }
                val target = File(
                    directory,
                    UUID
                        .randomUUID()
                        .toString(),
                )
                temporaryFile = target
                resolver
                    .openInputStream(uri)
                    ?.use { input ->

                        target
                            .outputStream()
                            .use {

                                input.copyTo(it)

                            }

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
                mapError = { cleanupError ->

                    cleanupError

                },
            ) {

                temporaryFile?.let { file ->

                    check(file.delete() || !file.exists()) {

                        "无法删除临时文件 ${file.name}"

                    }

                }

            }
                .onErr { cleanupError ->

                    error.addSuppressed(cleanupError)

                }
            Err(
                error = FileError(
                    message = "无法读取所选文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                ),
            )

        }

    }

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

            withContext(context = Dispatchers.IO) {

                val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
                File(
                    context.cacheDir,
                    "shared",
                )
                    .listFiles()
                    ?.filter {

                        it.lastModified() < cutoff

                    }
                    ?.forEach { file ->

                        check(file.delete() || !file.exists()) {

                            "无法删除临时文件 ${file.name}"

                        }

                    }
                Unit

            }

        }

}
