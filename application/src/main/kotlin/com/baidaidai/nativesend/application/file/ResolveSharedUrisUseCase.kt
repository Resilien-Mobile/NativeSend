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
     * 保留相同 URI 的首次出现，按照原顺序准备待发送文件。部分解析失败时调用方仍可使用成功项。
     *
     * ```kotlin
     * val selectionResult = resolveSharedUrisUseCase(sharedUris = selectedUris)
     * ```
     *
     * @param sharedUris 来自系统分享或选择器且已获得读取授权的 URI 字符串列表。
     * @return 可发送内容与逐项解析错误。空输入返回空结果，全部解析失败或批次处理失败时返回 [FileError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend operator fun invoke(
        sharedUris: List<String>
    ): Result<FileSelectionResult, FileError> =
        fileGateway.resolveSharedUris(sharedUris = sharedUris.distinct())

}
