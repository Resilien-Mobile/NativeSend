package com.baidaidai.nativesend.domain.file.gateway

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.github.michaelbull.result.Result

/** 封装共享内容解析、已接收文字读取与临时内容清理的领域契约。 */
interface FileGateway {

    /**
     * 按输入顺序解析共享项。内容提供者无法给出长度时，先缓存正文以取得协商所需的准确字节数。
     * 使用原始 URI 的共享项在发送结束前仍需要读取授权。
     *
     * ```kotlin
     * val selectionResult = fileGateway.resolveSharedUris(sharedUris = selectedUris)
     * ```
     *
     * @param sharedUris 系统分享或选择器给出的 URI 字符串列表，允许为空。
     * @return 可发送的共享项及逐项错误。空输入返回空结果，全部解析失败或批次处理失败时返回 [FileError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend fun resolveSharedUris(
        sharedUris: List<String>
    ): Result<FileSelectionResult, FileError>

    /**
     * 完整读取已保存的 UTF-8 文本。按实际读取的字节数检查上限，超限时保留原文件且不返回截断内容。
     *
     * ```kotlin
     * val charactersResult = fileGateway.readReceivedCharacters(receivedFileUri = savedUri)
     * ```
     *
     * @param receivedFileUri 已提交保存的本机内容 URI，调用方须有读取授权。
     * @return 不超过 256 KiB 的完整 UTF-8 原文。内容不可读、超限或编码无效时返回 [FileError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend fun readReceivedCharacters(
        receivedFileUri: String,
    ): Result<String, FileError>

    /**
     * 清理为发送而创建、最后修改时间早于 24 小时前的临时文件。原始文件和已接收的文件不在清理范围内。
     *
     * ```kotlin
     * val cleanupResult = fileGateway.cleanupExpiredSharedFiles()
     * ```
     *
     * @return 清理完成或无过期缓存时成功。删除失败返回 [FileError]，已删除的缓存不会恢复。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend fun cleanupExpiredSharedFiles(): Result<Unit, FileError>

}
