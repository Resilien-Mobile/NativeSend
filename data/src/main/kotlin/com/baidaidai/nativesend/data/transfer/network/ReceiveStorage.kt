package com.baidaidai.nativesend.data.transfer.network

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Result
import java.io.File

/**
 * 按用户保存位置和 Android 版本创建接收目标；目标创建失败会回滚已获取的文件资源。
 *
 * @param context 提供 ContentResolver、外部应用目录和 FileProvider authority，应使用应用 Context。
 */
internal class ReceiveStorage(
    private val context: Context,
) {

    // 接收目标选择与创建边界
    /**
     * 创建尚未提交的接收目标，并将平台失败转换为传输领域错误。
     *
     * @param fileName 对方提供的名称，创建前移除路径和非法字符，各存储实现负责避免覆盖已有文件。
     * @param mimeType 文件内容类型，用于文档提供器和下载集合的元数据。
     * @param saveDirectoryUri 用户已授权的文档树 URI；null 时按 Android 版本使用系统下载集合或应用下载目录。
     * @return Ok 携带尚未提交的文件目标及其关闭、提交和删除职责；创建失败为 Err，并回滚已取得的资源。
     */
    @Synchronized
    fun createReceivedFileDestination(
        fileName: String,
        mimeType: String,
        saveDirectoryUri: String?,
    ): Result<ReceivedFileDestination, TransferError> {

        val filePreparation = ReceivedFilePreparation()
        return catchingResult(
            mapError = { error ->

                filePreparation.cleanupAfterFailure(failureCause = error)
                TransferError(
                    message = "无法创建接收文件：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )

            },
        ) {

            val safeReceivedFileName = safeFileName(name = fileName)
            when {

                saveDirectoryUri != null -> createDocumentTreeDestination(
                    fileName = safeReceivedFileName,
                    mimeType = mimeType,
                    saveDirectoryUri = saveDirectoryUri,
                    filePreparation = filePreparation,
                )
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> createMediaStoreDestination(
                    fileName = safeReceivedFileName,
                    mimeType = mimeType,
                    filePreparation = filePreparation,
                )
                else -> createApplicationDownloadDestination(
                    fileName = safeReceivedFileName,
                    filePreparation = filePreparation,
                )

            }

        }

    }

    // 用户文档树存储
    /**
     * 在已授权文档树中分配不重名文件，并登记创建过程失败时的删除操作。
     *
     * @param fileName 已净化的目标名称，发生重名时在扩展名前追加递增序号。
     * @param mimeType 传给文档提供器的内容类型，决定新文档元数据。
     * @param saveDirectoryUri 用户授权且可写的文档树 URI，不可用时由创建入口返回 Err。
     * @param filePreparation 跟踪新文档删除动作和输出流，后续创建失败时回滚，不接管成功目标的生命周期。
     * @return 已打开输出流的文档树目标，commit 无额外操作，失败回滚时删除新文档。
     */
    private fun createDocumentTreeDestination(
        fileName: String,
        mimeType: String,
        saveDirectoryUri: String,
        filePreparation: ReceivedFilePreparation,
    ): ReceivedFileDestination {

        val resolver = context.contentResolver
        val documentTree =
            DocumentFile.fromTreeUri(
                context,
                Uri.parse(saveDirectoryUri),
            )
                ?: error("保存位置不可用，请重新选择文件夹")
        var availableFileName = fileName
        var duplicateFileIndex = 1
        while (documentTree.findFile(availableFileName) != null) {

            val stem =
                fileName.substringBeforeLast(
                    '.',
                    fileName,
                )
            val extension =
                fileName
                    .substringAfterLast(
                        '.',
                        "",
                    )
                    .let {

                        if (it.isBlank()) "" else ".$it"

                    }
            availableFileName = "$stem (${duplicateFileIndex++})$extension"

        }
        val receivedDocumentFile =
            documentTree.createFile(
                mimeType,
                availableFileName,
            ) ?: error("无法在所选文件夹创建文件")
        val deleteIncompleteFile = {

            check(receivedDocumentFile.delete() || !receivedDocumentFile.exists()) {

                "无法删除未完成的文件"

            }

        }
        filePreparation.registerIncompleteFileDeletion(deleteIncompleteFile = deleteIncompleteFile)
        val fileOutputStream = resolver.openOutputStream(
            receivedDocumentFile.uri,
            "w",
        ) ?: error("无法写入所选文件夹")
        filePreparation.registerOutputStream(outputStream = fileOutputStream)
        return ReceivedFileDestination(
            destinationUri = receivedDocumentFile.uri,
            outputStream = fileOutputStream,
            commitReceivedFile = {

            },
            deleteIncompleteFile = deleteIncompleteFile,
        )

    }

    // Android 10 及以上下载集合
    /**
     * 在 Android 10+ 的下载集合中创建 pending 文件，提交时再使文件对外可见。
     *
     * @param fileName 已净化的下载项显示名称，存入 Download/NativeSend。
     * @param mimeType 写入系统下载集合的内容类型。
     * @param filePreparation 登记已插入项的删除动作和已打开输出流，创建失败时清理。
     * @return IS_PENDING 为 1 的新下载目标；提交后解除 pending，使完整文件对外可见。
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun createMediaStoreDestination(
        fileName: String,
        mimeType: String,
        filePreparation: ReceivedFilePreparation,
    ): ReceivedFileDestination {

        val resolver = context.contentResolver
        val receivedDirectoryPath = "${Environment.DIRECTORY_DOWNLOADS}/NativeSend"
        val values =
            ContentValues()
                .apply {

                    put(
                        MediaStore.Downloads.DISPLAY_NAME,
                        fileName,
                    )
                    put(
                        MediaStore.Downloads.MIME_TYPE,
                        mimeType,
                    )
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        receivedDirectoryPath,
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
        val deleteIncompleteFile = {

            deleteMediaStoreIncompleteFile(
                contentResolver = resolver,
                destinationUri = uri,
            )

        }
        filePreparation.registerIncompleteFileDeletion(deleteIncompleteFile = deleteIncompleteFile)
        val fileOutputStream = resolver.openOutputStream(
            uri,
            "w",
        ) ?: error("无法写入下载文件")
        filePreparation.registerOutputStream(outputStream = fileOutputStream)
        return ReceivedFileDestination(
            destinationUri = uri,
            outputStream = fileOutputStream,
            commitReceivedFile = {

                val committedDownloadCount = resolver.update(
                    uri,
                    ContentValues()
                        .apply {

                            put(
                                MediaStore.Downloads.IS_PENDING,
                                0,
                            )

                        },
                    null,
                    null,
                )
                check(committedDownloadCount == 1) {

                    "下载文件未能完成保存"

                }

            },
            deleteIncompleteFile = deleteIncompleteFile,
        )

    }

    // Android 9 应用下载目录
    /**
     * 在 Android 9 的应用下载目录分配不重名文件，并生成可授予读取权限的 FileProvider 地址。
     *
     * @param fileName 已净化名称，Android 9 应用专属下载目录重名时追加前缀序号。
     * @param filePreparation 登记本地文件删除动作及输出流，FileProvider 地址生成等后续步骤失败时统一回滚。
     * @return 带可授予文件读取权限的 FileProvider 目标，成功提交无需额外平台操作。
     */
    private fun createApplicationDownloadDestination(
        fileName: String,
        filePreparation: ReceivedFilePreparation,
    ): ReceivedFileDestination {

        // Android 9：通过 FileProvider 暴露应用专属下载目录，无需存储权限。
        val directory =
            File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                "NativeSend",
            )
                .apply {

                    mkdirs()

                }
        var file =
            File(
                directory,
                fileName,
            )
        var duplicateFileIndex = 1
        while (file.exists()) {

            file =
                File(
                    directory,
                    "${duplicateFileIndex++}-$fileName",
                )

        }
        val deleteIncompleteFile = {

            check(file.delete() || !file.exists()) {

                "无法删除未完成的文件 ${file.name}"

            }

        }
        filePreparation.registerIncompleteFileDeletion(deleteIncompleteFile = deleteIncompleteFile)
        val fileOutputStream = file.outputStream()
        filePreparation.registerOutputStream(outputStream = fileOutputStream)
        val uri =
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.files",
                file,
            )
        return ReceivedFileDestination(
            destinationUri = uri,
            outputStream = fileOutputStream,
            commitReceivedFile = {

            },
            deleteIncompleteFile = deleteIncompleteFile,
        )

    }

    // 未完成下载项回滚
    /**
     * 删除未完成的系统下载项；已经不存在时视为成功，目标仍存在或无法确认时向清理边界报告失败。
     *
     * @param contentResolver 创建该下载项时使用的内容解析器，执行删除及必要的存在性复查。
     * @param destinationUri 需要回滚的未完成下载项 URI，已经不存在视为成功；无法删除或确认时交由清理边界保留失败原因。
     */
    private fun deleteMediaStoreIncompleteFile(
        contentResolver: ContentResolver,
        destinationUri: Uri,
    ) {

        val deletedRowCount = contentResolver.delete(
            destinationUri,
            null,
            null,
        )
        if (deletedRowCount > 0) return
        val incompleteFileExists = checkNotNull(
            value = contentResolver.query(
                destinationUri,
                arrayOf(MediaStore.MediaColumns._ID),
                null,
                null,
                null,
            ),
        ) {

            "无法确认未完成的下载文件是否已删除"

        }
            .use { cursor ->

                cursor.moveToFirst()

            }
        check(!incompleteFileExists) {

            "无法删除未完成的下载文件"

        }

    }

}
