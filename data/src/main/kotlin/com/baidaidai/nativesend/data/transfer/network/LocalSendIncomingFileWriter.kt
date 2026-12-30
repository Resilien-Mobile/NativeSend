package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.getOrElse
import java.io.ByteArrayInputStream
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 校验已授权上传的字节正文，将内容流式写入并提交到 Android 接收目标。
 * 文件和短文本均由 Ktor 请求入口切到 I/O 调度器，提交和完成事件之间不再切换调度器。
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
        incomingFileUpload: IncomingFileUpload,
    ): Result<TransferRecord, TransferError> =
        catchingResult(mapError = ::createReceivingError) {

            validateDeclaredBodyLength(incomingFileUpload = incomingFileUpload)
            IncomingFileContent(
                receivingSession = incomingFileUpload.receivingSession,
                sharedFile = incomingFileUpload.sharedFile,
                inputStream = incomingFileUpload.httpRequest.inputStream,
                transferRecordId = incomingFileUpload.transferRecordId,
                shouldCheckEndOfStream = hasChunkedBody(httpRequest = incomingFileUpload.httpRequest),
            )

        }
            .andThen { incomingFileContent ->

                writeIncomingFileContent(incomingFileContent = incomingFileContent)

            }

    /**
     * 将已经证明完整的单项文字正文交给与文件上传相同的长度、摘要和提交管线。
     *
     * @param receivingSession 已获批准的会话，提供取消检查、文件摘要和逐文件记录前缀。
     * @param sharedFile 含完整 UTF-8 文字的单个 text 文件；正文最多 16 KiB，编码长度必须等于声明大小。
     * @param transferRecordId 接收方为这份文字建立的唯一记录标识。
     * @return 文字已经写入并提交后为 Ok 完成记录；缺少正文、长度无效、摘要或保存失败为 Err。
     */
    suspend fun saveInlineCharacters(
        receivingSession: IncomingTransferSession,
        sharedFile: SharedFile,
        transferRecordId: String,
    ): Result<TransferRecord, TransferError> =
        catchingResult(mapError = ::createReceivingError) {

            val characters = requireNotNull(value = sharedFile.text) {

                "缺少完整文字内容"

            }
            val characterBytes = characters.toByteArray(charset = Charsets.UTF_8)
            require(characterBytes.size <= LOCAL_SEND_INLINE_CHARACTERS_MAX_BYTES &&
                characterBytes.size.toLong() == sharedFile.size) {

                "文字内容与声明大小不符"

            }
            IncomingFileContent(
                receivingSession = receivingSession,
                sharedFile = sharedFile,
                inputStream = ByteArrayInputStream(characterBytes),
                transferRecordId = transferRecordId,
                shouldCheckEndOfStream = true,
            )

        }
            .andThen { incomingFileContent ->

                writeIncomingFileContent(incomingFileContent = incomingFileContent)

            }

    // 上传与内联文字共用的保存事务
    /**
     * 创建输出目标、流式复制并提交完整正文；任一失败都删除未完成目标，完成事件由接收会话统一发布。
     *
     * @param incomingFileContent 已验证传输边界的正文及元数据，包含会话、完整长度和实际输入流。
     * @return 提交成功后返回保留原创建时间的完成记录；写入或提交失败返回领域错误，并保留回滚失败原因。
     */
    private suspend fun writeIncomingFileContent(
        incomingFileContent: IncomingFileContent,
    ): Result<TransferRecord, TransferError> {

        val receivingSession = incomingFileContent.receivingSession
        val contentInputStream = incomingFileContent.inputStream
        receivingSession.activeInputStreams.add(contentInputStream)
        return try {

            catchingResult(mapError = ::createReceivingError) {

                checkReceivingSessionActive(receivingSession = receivingSession)
                val fileDestination = receiveStorage
                    .createReceivedFileDestination(
                        fileName = incomingFileContent.sharedFile.name,
                        mimeType = incomingFileContent.sharedFile.mimeType,
                        saveDirectoryUri = loadAppSettings()
                            .saveTreeUri,
                    )
                    .getOrElse { transferError ->

                        return Err(error = transferError)

                    }

                // use 保证取消、输出流打开失败和校验失败均回滚，清理异常保留在原始原因中。
                fileDestination.use { destination ->

                    checkReceivingSessionActive(receivingSession = receivingSession)
                    transferStateStore.markFileTransferring(transferRecordId = incomingFileContent.transferRecordId)
                    val actualChecksum = copyIncomingFileBytes(
                        incomingFileContent = incomingFileContent,
                        receivedFileDestination = destination,
                    )
                    validateReceivedChecksum(
                        incomingFileContent = incomingFileContent,
                        actualChecksum = actualChecksum,
                    )

                    // 先准备完成记录，再提交文件，避免提交后构造记录失败。
                    val completedRecord = createCompletedTransferRecord(
                        incomingFileContent = incomingFileContent,
                        receivedFileDestination = destination,
                    )
                    checkReceivingSessionActive(receivingSession = receivingSession)
                    destination.commit()
                    completedRecord

                }

            }

        } finally {

            receivingSession.activeInputStreams.remove(contentInputStream)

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
     * @param incomingFileContent 提供协商大小、实际正文流、取消状态及记录 ID；每次写入刷新会话活动时间，并限流更新进度。
     * @param receivedFileDestination 本次接收的独占目标，本方法打开并以 use 关闭输出流；失败后的目标删除由调用方负责。
     * @return 实际写入正文的 SHA-256 小写十六进制字符串；短读、超长分块正文或取消由外层转换为 Err。
     */
    private suspend fun copyIncomingFileBytes(
        incomingFileContent: IncomingFileContent,
        receivedFileDestination: ReceivedFileDestination,
    ): String {

        val receivingSession = incomingFileContent.receivingSession
        val declaredFileSize = incomingFileContent.sharedFile.size
        val contentInputStream = incomingFileContent.inputStream
        val messageDigest = MessageDigest.getInstance("SHA-256")
        val readBuffer = ByteArray(size = LOCAL_SEND_FILE_BUFFER_BYTES)
        var receivedBytes = 0L
        var lastProgressUpdateTimeMillis = 0L
        receivedFileDestination
            .openOutputStream()
            .use { fileOutputStream ->

                while (receivedBytes < declaredFileSize) {

                    checkReceivingSessionActive(receivingSession = receivingSession)
                    val readBytes = contentInputStream.read(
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
                    if (receivingSession.lastActivityTimeMillis - lastProgressUpdateTimeMillis > LOCAL_SEND_PROGRESS_INTERVAL_MILLIS ||
                        receivedBytes == declaredFileSize
                    ) {

                        transferStateStore.updateTransferredBytes(
                            transferRecordId = incomingFileContent.transferRecordId,
                            transferredBytes = receivedBytes,
                        )
                        lastProgressUpdateTimeMillis = receivingSession.lastActivityTimeMillis

                    }

                }
                if (incomingFileContent.shouldCheckEndOfStream && contentInputStream.read() != -1) {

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
     * @param incomingFileContent 提供文件 ID 与会话内可选的预期 SHA-256；没有提供摘要时跳过比对。
     * @param actualChecksum 复制实际正文得到的摘要，必须与已规范化的协商摘要一致，不匹配由写入边界返回 Err。
     */
    private fun validateReceivedChecksum(
        incomingFileContent: IncomingFileContent,
        actualChecksum: String,
    ) {

        val expectedChecksum = incomingFileContent.receivingSession.expectedChecksums[incomingFileContent.sharedFile.id]
        if (expectedChecksum != null && actualChecksum != expectedChecksum) {

            throw IncomingChecksumMismatchException(message = "SHA-256 校验失败")

        }

    }

    /**
     * 在打开文件、每次读写和提交前检查会话取消状态，阻止继续写入已撤销的会话。
     *
     * @param receivingSession 当前接收批次；读取其取消标记，取消时中止当前写入步骤，交给接收入口回滚并返回 Err。
     */
    private suspend fun checkReceivingSessionActive(
        receivingSession: IncomingTransferSession
    ) {

        currentCoroutineContext()
            .ensureActive()
        if (receivingSession.isCancelled.get()) throw IOException("传输已取消")

    }

    // 完成记录与失败映射
    /**
     * 为通过校验的文件预先构造完成记录，保留创建时间及来源平台，供后续通知使用。
     *
     * @param incomingFileContent 提供文件名、声明大小、发送设备和原记录 ID，原记录创建时间会被保留。
     * @param receivedFileDestination 待提交的文件目标，提供提交后可分享的实际文件 URI。
     * @return 保留来源平台、状态 Completed 且已传字节等于总大小的接收记录；仅构造对象，不发布通知事件。
     */
    private fun createCompletedTransferRecord(
        incomingFileContent: IncomingFileContent,
        receivedFileDestination: ReceivedFileDestination,
    ): TransferRecord = TransferRecord(
        id = incomingFileContent.transferRecordId,
        fileName = incomingFileContent.sharedFile.name,
        peerName = incomingFileContent.receivingSession.sendingPeer.alias,
        peerDevicePlatform = incomingFileContent.receivingSession.sendingPeer.devicePlatform,
        peerDeviceType = incomingFileContent.receivingSession.sendingPeer.deviceType,
        direction = Direction.Receive,
        totalBytes = incomingFileContent.sharedFile.size,
        transferredBytes = incomingFileContent.sharedFile.size,
        status = TransferStatus.Completed,
        createdAt = transferStateStore.findTransferCreationTime(transferRecordId = incomingFileContent.transferRecordId),
        uri = receivedFileDestination.destinationUri.toString(),
        mimeType = incomingFileContent.sharedFile.mimeType,
    )

    /**
     * 将接收边界捕获的原始原因包装为领域失败，保留根因供错误弹窗与协议响应映射。
     *
     * @param error 长度、正文读写、摘要或存储提交产生的原始失败原因。
     * @return 保留原 cause 和可显示说明的传输领域错误。
     */
    private fun createReceivingError(
        error: Throwable,
    ): TransferError = TransferError(
        message = error.message ?: "无法接收文件",
        cause = error,
    )

}
