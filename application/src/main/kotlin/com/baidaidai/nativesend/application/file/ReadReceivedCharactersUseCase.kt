package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.file.model.MAX_RECEIVED_CHARACTERS_BYTES
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 只为已经保存成功的接收文本读取完整原文，供前台弹窗复制或显式打开文本链接。
 *
 * @property fileGateway 读取本机已保存正文并检查实际字节上限和 UTF-8 编码的文件适配接口。
 */
class ReadReceivedCharactersUseCase @Inject constructor(
    private val fileGateway: FileGateway,
) {

    // 接收完成文字校验与读取

    /**
     * 先检查接收状态、内容类型、保存位置和声明大小，再读取全文。失败时仍可通过原保存位置访问已接收文件。
     *
     * ```kotlin
     * val charactersResult = readReceivedCharactersUseCase(receivedFileRecord = receivedFile)
     * ```
     *
     * @param receivedFileRecord 已保存的接收记录，必须为文本类型且具备可读的本机 URI。
     * @return 不超过 256 KiB 的完整 UTF-8 原文。记录无效、声明或实际内容超限、读取失败时返回 [FileError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend operator fun invoke(
        receivedFileRecord: TransferRecord,
    ): Result<String, FileError> {

        if (receivedFileRecord.direction != Direction.Receive || receivedFileRecord.status != TransferStatus.Completed) {

            return Err(
                error = FileError(
                    title = "无法读取收到的文本",
                    message = "仅能读取已经接收并保存完成的文本文件",
                ),
            )

        }
        if (!receivedFileRecord.mimeType.startsWith(prefix = "text/", ignoreCase = true)) {

            return Err(
                error = FileError(
                    title = "无法读取收到的文本",
                    message = "收到的内容不是文本文件，请通过文件管理器打开",
                ),
            )

        }
        val receivedFileUri = receivedFileRecord.uri
        if (receivedFileUri.isNullOrBlank() || receivedFileRecord.totalBytes < 0) {

            return Err(
                error = FileError(
                    title = "无法读取收到的文本",
                    message = "收到的文本缺少有效的保存位置或字节长度",
                ),
            )

        }
        if (receivedFileRecord.totalBytes > MAX_RECEIVED_CHARACTERS_BYTES) {

            return Err(
                error = FileError(
                    title = "文本过大，无法直接复制",
                    message = "文本已保存，但超过前台复制的 256 KiB 限制，请通过文件管理器打开原文件。不会截断正文。",
                ),
            )

        }
        return fileGateway.readReceivedCharacters(receivedFileUri = receivedFileUri)

    }

}
