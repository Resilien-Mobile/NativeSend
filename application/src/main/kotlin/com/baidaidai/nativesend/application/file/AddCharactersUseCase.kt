package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import javax.inject.Inject

/** 校验文字内容并创建 UTF-8 文本共享项；空白内容返回文件领域错误。 */
class AddCharactersUseCase @Inject constructor() {

    /**
     * 将输入原样附加到名为“文本.txt”的共享项，保留首尾空白和换行。调用方负责将结果加入待发送列表。
     *
     * ```kotlin
     * val sharedText = addCharactersUseCase(characters = "会议地点见附件")
     * ```
     *
     * @param characters 要发送的文字或链接，至少包含一个非空白字符。
     * @return 包含完整原文和 UTF-8 字节长度的 [SharedFile]，空白输入返回 [FileError]。
     */
    operator fun invoke(
        characters: String
    ): Result<SharedFile, FileError> {

        if (characters.isBlank()) {

            return Err(error = FileError(message = "请输入要发送的文字"))

        }
        return Ok(
            value = SharedFile(
                name = "文本.txt",
                size = characters
                    .toByteArray(charset = Charsets.UTF_8)
                    .size
                    .toLong(),
                mimeType = "text/plain",
                text = characters,
            ),
        )

    }

}
