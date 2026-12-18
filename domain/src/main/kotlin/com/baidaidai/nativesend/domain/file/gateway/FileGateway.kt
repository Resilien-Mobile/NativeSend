package com.baidaidai.nativesend.domain.file.gateway

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.github.michaelbull.result.Result

/** 封装共享内容解析、已接收文字读取与临时内容清理的领域契约。 */
interface FileGateway {

    /**
     * 解析 URI 指向的文件与媒体，部分失败时保留可用共享项及原始领域错误。
     *
     * @param sharedUris 系统分享或选择器给出的 URI 字符串列表；调用方须拥有可读取内容的授权。
     * @return 成功准备的共享项与各项解析错误；无法完成批次解析时返回文件领域错误。
     */
    suspend fun resolveSharedUris(
        sharedUris: List<String>
    ): Result<FileSelectionResult, FileError>

    /**
     * 完整读取已经保存的 UTF-8 文字，超过前台复制限制时返回错误而不截断正文。
     *
     * @param receivedFileUri 已提交接收文件的本机内容 URI，调用方须具有读取授权。
     * @return 不超过 256 KiB 的完整 UTF-8 原文；内容不可读、超限或编码无效时返回文件领域错误。
     */
    suspend fun readReceivedCharacters(
        receivedFileUri: String,
    ): Result<String, FileError>

    /**
     * 删除已过期的临时共享内容，失败返回文件领域错误。
     *
     * @return 清理操作结果；读取或删除缓存失败时返回文件领域错误。
     */
    suspend fun cleanupExpiredSharedFiles(): Result<Unit, FileError>

}
