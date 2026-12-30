package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.Uri
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.getOrElse
import io.ktor.http.ContentType
import io.ktor.http.content.OutgoingContent
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * 将一份共享内容流式写入 Ktor 请求体，独立负责字节进度与长度校验。
 *
 * @param context 通过 ContentResolver 打开 URI 内容，调用方应传应用 Context。
 * @param sharedFile 当前请求唯一对应的文件或文字，声明大小必须已确定且与实际内容一致。
 * @param outgoingTransferSession 所属发送批次，读取取消标记并使用本地会话 ID 定位进度记录。
 * @param transferStateStore 在字节成功写入网络通道后发布该文件的累计进度。
 */
internal class LocalSendFileUploadContent(
    private val context: Context,
    private val sharedFile: SharedFile,
    private val outgoingTransferSession: OutgoingTransferSession,
    private val transferStateStore: LocalSendTransferStateStore,
) : OutgoingContent.WriteChannelContent() {

    // 请求体元数据与进度记录定位
    override val contentType = ContentType.parse(value = sharedFile.mimeType)
    override val contentLength = sharedFile.size
    private val transferRecordId = "${outgoingTransferSession.localSessionId}:${sharedFile.id}"

    // Ktor 正文写入入口
    /**
     * 通过 I/O 契约终止失败的请求体，领域失败由发送协调器原样返回。
     *
     * @param channel Ktor 管理的请求正文写通道，本方法逐块写入但不接管通道关闭；失败通过 I/O 适配保留领域错误。
     */
    override suspend fun writeTo(
        channel: ByteWriteChannel
    ) {

        copySharedFileToRequestChannel(requestChannel = channel)
            .getOrElse { transferError ->

                throw TransferBodyIOException(transferError = transferError)

            }

    }

    // 内容复制与进度发布
    /**
     * 按 64 KiB 分块读取源文件，并在写入通道后每约 100ms 发布字节进度。
     *
     * @param requestChannel 当前请求的正文通道，写入完成后才推进已传字节；源输入流始终用 use 关闭。
     * @return 写入完整且长度匹配时为 Ok，打开、读写或长度变化等失败为 Err。请求协程取消会关闭源输入流并继续传播。
     */
    private suspend fun copySharedFileToRequestChannel(
        requestChannel: ByteWriteChannel
    ): Result<Unit, TransferError> =
        catchingResult(
            mapError = { error ->

                TransferError(
                    message = error.message ?: "无法读取待发送文件 ${sharedFile.name}",
                    cause = error,
                )

            },
        ) {

            withContext(context = Dispatchers.IO) {

                checkUploadActive()
                openSharedFileInputStream()
                    .use { sourceInputStream ->

                        val readBuffer = ByteArray(size = LOCAL_SEND_FILE_BUFFER_BYTES)
                        var transferredBytes = 0L
                        var lastProgressTimeMillis = 0L
                        while (true) {

                            checkUploadActive()
                            val readBytes = sourceInputStream.read(readBuffer)
                            if (readBytes < 0) break
                            if (readBytes == 0) continue
                            transferredBytes += readBytes
                            if (transferredBytes > sharedFile.size) throw IOException("文件大小已改变，请重新选择")
                            requestChannel.writeFully(
                                value = readBuffer,
                                startIndex = 0,
                                endIndex = readBytes,
                            )
                            val currentTimeMillis = System.currentTimeMillis()
                            if (currentTimeMillis - lastProgressTimeMillis > LOCAL_SEND_PROGRESS_INTERVAL_MILLIS || transferredBytes == sharedFile.size) {

                                transferStateStore.updateTransferredBytes(
                                    transferRecordId = transferRecordId,
                                    transferredBytes = transferredBytes,
                                )
                                lastProgressTimeMillis = currentTimeMillis

                            }

                        }
                        if (transferredBytes != sharedFile.size) throw IOException("文件内容不完整，请重新选择")

                    }

            }

        }

    // 源内容打开与会话检查
    /**
     * 将文字转成 UTF-8 流，或通过 ContentResolver 打开文件、图片与本地缓存 URI。
     *
     * @return 文字的 UTF-8 内存流或 URI 对应输入流，调用方负责关闭；内容不存在或无法打开时交给复制边界返回 Err。
     */
    private fun openSharedFileInputStream(): InputStream =
        sharedFile.text?.let { characters ->

            ByteArrayInputStream(characters.toByteArray(charset = Charsets.UTF_8))

        }
            ?: sharedFile.uri?.let { sharedFileUri ->

                context.contentResolver.openInputStream(Uri.parse(sharedFileUri))

            }
            ?: throw IOException("无法打开文件 ${sharedFile.name}")

    /** 打开文件和每次读取前均检查请求协程与批次标记，防止已取消的上传继续读取文件。 */
    private suspend fun checkUploadActive() {

        currentCoroutineContext()
            .ensureActive()
        if (outgoingTransferSession.isCancelled.get()) throw IOException("传输已取消")

    }

}
