package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import javax.inject.Inject

class PrepareTextUseCase @Inject constructor() {
    operator fun invoke(text: String): Result<SharedFile, FileError> {
        if (text.isBlank()) {
            return Err(error = FileError(message = "请输入要发送的文字"))
        }
        return Ok(
            value = SharedFile(
                name = "文本.txt",
                size = text.toByteArray(charset = Charsets.UTF_8).size.toLong(),
                mimeType = "text/plain",
                text = text,
            ),
        )
    }
}
