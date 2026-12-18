package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 解析系统分享或选择器返回的 URI，保留可读取内容及各项解析错误。
 *
 * @property fileGateway 负责读取系统内容提供者、准备可传输文件和报告解析失败的文件适配接口。
 */
class ResolveSharedUrisUseCase @Inject constructor(
    private val fileGateway: FileGateway,
) {

    /**
     * 解析系统分享或选择器返回的 URI，保留可读取内容及各项解析错误。
     *
     * @param sharedUris 系统分享或选择器给出的 URI 字符串；按输入顺序尝试解析，单项失败保留在结果中。
     * @return 可发送内容与逐项解析错误；批次操作无法完成时返回文件领域错误。
     */
    suspend operator fun invoke(
        sharedUris: List<String>
    ): Result<FileSelectionResult, FileError> =
        fileGateway.resolveSharedUris(sharedUris = sharedUris)

}
