package com.baidaidai.nativesend.ui.uistate

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.file.error.FileError
import com.github.michaelbull.result.getOrElse
import java.net.URI
import java.util.Locale

/**
 * 仅识别完整正文中的单个可交给系统查看的链接，不把普通句子或本地文件地址当作打开入口。
 *
 * @param characters 用户收到的完整文字；仅 URI 两侧空白可忽略，正文中包含空白或控制字符时不作为链接。
 * @return 受支持的网页、邮件、拨号或地图 URI 原文；格式无效、无目标或其他 scheme 返回 null。
 */
fun resolveIncomingCharactersUri(
    characters: String,
): String? {

    val uriCharacters = characters.trim()
    if (uriCharacters.isEmpty() || uriCharacters.any { character ->

            character.isWhitespace() || character.isISOControl()

        }) return null
    val parsedUri = catchingResult(
        mapError = { error ->

            FileError(
                title = "链接格式无效",
                message = "收到的文字不是完整的可打开链接",
                cause = error,
            )

        },
    ) {

        URI(uriCharacters)

    }
        .getOrElse {

            return null

        }
    val canOpenUri = when (parsedUri.scheme?.lowercase(Locale.ROOT)) {

        "http", "https" -> {

            !parsedUri.host.isNullOrBlank() && (parsedUri.port == -1 || parsedUri.port in 1..65535)

        }
        "mailto" -> {

            val recipient = parsedUri.schemeSpecificPart.substringBefore(delimiter = '?')
            recipient.matches(regex = Regex(pattern = "[^@\\s]+@[^@\\s]+"))

        }
        "tel" -> {

            parsedUri.schemeSpecificPart.matches(regex = Regex(pattern = "[+0-9][0-9().+*#-]*"))

        }
        "geo" -> {

            val coordinates = parsedUri.schemeSpecificPart
                .substringBefore(delimiter = '?')
                .split(',')
            coordinates.size in 2..3 &&
                coordinates[0]
                    .toDoubleOrNull()
                    ?.let { latitude ->

                        latitude in -90.0..90.0

                    } == true &&
                coordinates[1]
                    .toDoubleOrNull()
                    ?.let { longitude ->

                        longitude in -180.0..180.0

                    } == true &&
                (coordinates.size == 2 || coordinates[2]
                    .toDoubleOrNull()
                    ?.isFinite() == true)

        }
        else -> {

            false

        }

    }
    return uriCharacters.takeIf {

        canOpenUri

    }

}
