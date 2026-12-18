package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.getOrElse
import com.github.michaelbull.result.onErr
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 校验已授权上传的字节正文，将内容流式写入并提交到 Android 接收目标。
 *
 * @param receiveStorage 为已授权文件创建可提交、可回滚的 Android 存储目标。
 * @param transferStateStore 更新实际写入进度并读取原记录创建时间，不在此处发布接收完成事件。
 * @param loadAppSettings 打开文件目标时读取最新保存目录配置。
 */
internal class LocalSendIncomingFileWriter(
    private val receiveStorage: ReceiveStorage,
    private val transferStateStore: LocalSendTransferStateStore,
    private val loadAppSettings: () -> AppSettings,
) {

    // 接收写入入口
    /**
     * 校验长度、写入内容并检查 SHA-256，成功提交后返回完整文件记录。
     *
     * 此方法不发送接收完成事件；由会话接收器确认该文件只完成一次后发布。
     * 文件写入、关闭或提交失败会回滚目标，清理失败附加到领域错误的原始原因。
     *
     * @param incomingFileUpload 已完成会话、来源和令牌授权的单次上传，含请求正文、声明元数据及唯一记录 ID。
     * @return 内容、长度和可选摘要验证通过并提交保存后为 Ok 完成记录；写入或提交失败为 Err，回滚异常附加原 cause。
     */
    suspend fun receiveAndSaveFile(
        incomingFileUpload: IncomingFileUpload
    ): Result<TransferRecord, TransferError> {

        var receivedFileDestination: ReceivedFileDestination? = null
        val receivingSession = incomingFileUpload.receivingSession
        val requestInputStream = incomingFileUpload.httpRequest.inputStream
        return try {

            withContext(context = Dispatchers.IO) {

                validateDeclaredBodyLength(incomingFileUpload = incomingFileUpload)
                checkReceivingSessionActive(receivingSession = receivingSession)
                receivingSession.activeInputStreams.add(requestInputStream)
                val fileDestination = receiveStorage
                    .createReceivedFileDestination(
                        fileName = incomingFileUpload.sharedFile.name,
                        mimeType = incomingFileUpload.sharedFile.mimeType,
                        saveDirectoryUri = loadAppSettings()
                            .saveTreeUri,
                    )
                    .getOrElse { transferError ->

                        return@withContext Err(error = transferError)

                    }
                receivedFileDestination = fileDestination
                checkReceivingSessionActive(receivingSession = receivingSession)
                transferStateStore.markFileTransferring(transferRecordId = incomingFileUpload.transferRecordId)
                val actualChecksum = copyIncomingFileBytes(
                    incomingFileUpload = incomingFileUpload,
                    receivedFileDestination = fileDestination,
                )
                checkReceivingSessionActive(receivingSession = receivingSession)
                validateReceivedChecksum(
                    incomingFileUpload = incomingFileUpload,
                    actualChecksum = actualChecksum,
                )
                fileDestination.commitReceivedFile()
                Ok(
                    value = createCompletedTransferRecord(
                        incomingFileUpload = incomingFileUpload,
                        receivedFileDestination = fileDestination,
                    ),
                )

            }

        } catch (error: Throwable) {

            receivedFileDestination?.let { fileDestination ->

                cleanupFailedReceivedFile(
                    receivedFileDestination = fileDestination,
                    originalError = error,
                )

            }
            Err(
                error = TransferError(
                    message = error.message ?: "无法接收文件",
                    cause = error,
                ),
            )

        } finally {

            receivingSession.activeInputStreams.remove(requestInputStream)

        }

    }

    // 正文格式与字节复制
    /**
     * 验证请求长度与协商值一致；HTTP 分块正文已经由 Ktor 解码，实际字节数在复制时校验。
     *
     * @param incomingFileUpload 包含协商大小和 HTTP 长度头的上传；仅允许匹配的 Content-Length 或无长度头的 chunked 正文。
     */
    private fun validateDeclaredBodyLength(
        incomingFileUpload: IncomingFileUpload
    ) {

        val httpRequest = incomingFileUpload.httpRequest
        val declaredContentLength = httpRequest.headers["content-length"]
            ?.toLongOrNull()
        val transferEncoding = httpRequest.headers["transfer-encoding"]
        val isChunked = hasChunkedBody(httpRequest = httpRequest)
        if (!isChunked && (declaredContentLength != incomingFileUpload.sharedFile.size || transferEncoding != null)) {

            throw IncomingBodyFormatException(message = "文件大小与声明不符")

        }

    }

    /**
     * 识别合法的无 Content-Length 分块请求，供长度和尾部校验复用。
     *
     * @param httpRequest 检查经过规范化的请求头，不读取正文或修改输入流。
     * @return Transfer-Encoding 为 chunked 且不存在 Content-Length 时为 true，其他情况为 false。
     */
    private fun hasChunkedBody(
        httpRequest: LocalSendHttpRequest
    ): Boolean =
        httpRequest.headers["transfer-encoding"]
            .equals(other = "chunked", ignoreCase = true) &&
            httpRequest.headers["content-length"] == null

    /**
     * 按 64 KiB 复制正文、刷新会话活动时间与限流进度，并返回实际 SHA-256。
     *
     * @param incomingFileUpload 提供协商大小、正文流、取消状态及记录 ID；每次写入刷新会话活动时间，并限流更新进度。
     * @param receivedFileDestination 已打开的输出目标，本方法以 use 关闭输出流；失败后的目标删除由调用方负责。
     * @return 实际写入正文的 SHA-256 小写十六进制字符串；短读、超长分块正文或取消由外层转换为 Err。
     */
    private fun copyIncomingFileBytes(
        incomingFileUpload: IncomingFileUpload,
        receivedFileDestination: ReceivedFileDestination,
    ): String {

        val receivingSession = incomingFileUpload.receivingSession
        val declaredFileSize = incomingFileUpload.sharedFile.size
        val requestInputStream = incomingFileUpload.httpRequest.inputStream
        val messageDigest = MessageDigest.getInstance("SHA-256")
        val readBuffer = ByteArray(size = 65_536)
        var receivedBytes = 0L
        var lastProgressUpdateTimeMillis = 0L
        receivedFileDestination.outputStream.use { fileOutputStream ->

            while (receivedBytes < declaredFileSize) {

                checkReceivingSessionActive(receivingSession = receivingSession)
                val readBytes = requestInputStream.read(
                    readBuffer,
                    0,
                    minOf(
                        readBuffer.size.toLong(),
                        declaredFileSize - receivedBytes,
                    )
                        .toInt(),
                )
                if (readBytes < 0) throw IncomingBodyFormatException(message = "文件内容不完整")
                if (readBytes == 0) continue
                fileOutputStream.write(
                    readBuffer,
                    0,
                    readBytes,
                )
                messageDigest.update(
                    readBuffer,
                    0,
                    readBytes,
                )
                receivedBytes += readBytes
                receivingSession.lastActivityTimeMillis = System.currentTimeMillis()
                if (receivingSession.lastActivityTimeMillis - lastProgressUpdateTimeMillis > 100 ||
                    receivedBytes == declaredFileSize
                ) {

                    transferStateStore.updateTransferredBytes(
                        transferRecordId = incomingFileUpload.transferRecordId,
                        transferredBytes = receivedBytes,
                    )
                    lastProgressUpdateTimeMillis = receivingSession.lastActivityTimeMillis

                }

            }
            if (hasChunkedBody(httpRequest = incomingFileUpload.httpRequest) && requestInputStream.read() != -1) {

                throw IncomingBodyFormatException(message = "文件大小与声明不符")

            }
            fileOutputStream.flush()

        }
        return messageDigest
            .digest()
            .joinToString(separator = "") { byteValue ->

                "%02x".format(byteValue)

            }

    }

    // 完整性和取消检查
    /**
     * 协商提供 SHA-256 时拒绝不匹配内容，由写入边界转换成可映射 HTTP 422 的领域失败。
     *
     * @param incomingFileUpload 提供文件 ID 与会话内可选的预期 SHA-256；没有提供摘要时跳过比对。
     * @param actualChecksum 复制实际正文得到的摘要，必须与已规范化的协商摘要一致，不匹配由写入边界返回 Err。
     */
    private fun validateReceivedChecksum(
        incomingFileUpload: IncomingFileUpload,
        actualChecksum: String,
    ) {

        val expectedChecksum = incomingFileUpload.receivingSession.expectedChecksums[incomingFileUpload.sharedFile.id]
        if (expectedChecksum != null && actualChecksum != expectedChecksum) {

            throw IncomingChecksumMismatchException(message = "SHA-256 校验失败")

        }

    }

    /**
     * 在打开文件、每次读写和提交前检查会话取消状态，阻止继续写入已撤销的会话。
     *
     * @param receivingSession 当前接收批次；读取其取消标记，取消时中止当前写入步骤，交给接收入口回滚并返回 Err。
     */
    private fun checkReceivingSessionActive(
        receivingSession: IncomingTransferSession
    ) {

        if (receivingSession.isCancelled.get()) throw IOException("传输已取消")

    }

    // 完成记录构造与失败回滚
    /**
     * 为已经提交的文件构造完成记录，保留协商阶段建立的创建时间。
     *
     * @param incomingFileUpload 提供文件名、声明大小、发送设备和原记录 ID，原记录创建时间会被保留。
     * @param receivedFileDestination 已成功提交的文件目标，用其可分享 URI 填入完成记录。
     * @return 状态 Completed 且已传字节等于总大小的接收记录；此处仅构造对象，不发布通知事件。
     */
    private fun createCompletedTransferRecord(
        incomingFileUpload: IncomingFileUpload,
        receivedFileDestination: ReceivedFileDestination,
    ): TransferRecord = TransferRecord(
        id = incomingFileUpload.transferRecordId,
        fileName = incomingFileUpload.sharedFile.name,
        peerName = incomingFileUpload.receivingSession.sendingPeer.alias,
        direction = Direction.Receive,
        totalBytes = incomingFileUpload.sharedFile.size,
        transferredBytes = incomingFileUpload.sharedFile.size,
        status = TransferStatus.Completed,
        createdAt = transferStateStore.findTransferCreationTime(transferRecordId = incomingFileUpload.transferRecordId),
        uri = receivedFileDestination.destinationUri.toString(),
        mimeType = incomingFileUpload.sharedFile.mimeType,
    )

    /**
     * 分别尝试关闭输出和删除目标，任一清理失败都附加到最初失败而不覆盖它。
     *
     * @param receivedFileDestination 失败时已分配的目标，分别尝试关闭输出流和删除不完整文件。
     * @param originalError 最初写入或提交失败原因，每个不同的清理异常作为 suppressed 附加，避免覆盖原错误。
     */
    private fun cleanupFailedReceivedFile(
        receivedFileDestination: ReceivedFileDestination,
        originalError: Throwable,
    ) {

        catchingResult(mapError = { cleanupError ->

            cleanupError

        }) {

            receivedFileDestination.outputStream.close()

        }
            .onErr { cleanupError ->

                if (cleanupError !== originalError) originalError.addSuppressed(cleanupError)

            }
        catchingResult(mapError = { cleanupError ->

            cleanupError

        }) {

            receivedFileDestination.deleteIncompleteFile()

        }
            .onErr { cleanupError ->

                if (cleanupError !== originalError) originalError.addSuppressed(cleanupError)

            }

    }

}
