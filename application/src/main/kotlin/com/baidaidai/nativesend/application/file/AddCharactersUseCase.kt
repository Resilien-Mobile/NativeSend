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
     * 校验文字内容并创建 UTF-8 文本共享项；空白内容返回文件领域错误。
     *
     * @param characters 要原样发送的文字或链接；不能全部为空白，字节长度按 UTF-8 计算。
     * @return 包含完整文字和实际字节长度的文本共享项；空白输入返回文件领域错误。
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
