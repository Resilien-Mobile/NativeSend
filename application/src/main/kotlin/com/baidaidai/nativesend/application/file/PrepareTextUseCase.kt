package com.baidaidai.nativesend.application.file

import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import javax.inject.Inject

class PrepareTextUseCase @Inject constructor() {
    operator fun invoke(text: String): SharedFile {
        require(text.isNotBlank()) { "请输入要发送的文字" }
        return SharedFile(
            name = "文本.txt",
            size = text.toByteArray(charset = Charsets.UTF_8).size.toLong(),
            mimeType = "text/plain",
            text = text,
        )
    }
}
