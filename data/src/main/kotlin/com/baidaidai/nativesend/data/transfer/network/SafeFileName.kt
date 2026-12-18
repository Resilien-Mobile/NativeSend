package com.baidaidai.nativesend.data.transfer.network

/**
 * 去除路径、控制字符和跨平台非法字符，生成可落盘且长度受限的单个文件名。
 *
 * @param name 对端提供的原始文件名，可能含路径、控制字符或跨平台非法字符。
 * @return 最后一段路径经字符替换、去空白及 220 字符截断后的名称；空白、点或双点回退为 file。
 */
fun safeFileName(
    name: String
): String =
    name
        .replace(
            '\\',
            '/',
        )
        .substringAfterLast('/')
        .replace(
            Regex("[\\p{Cntrl}:*?\"<>|]"),
            "_",
        )
        .trim()
        .take(220)
        .let {

            if (it.isBlank() || it == "." || it == "..") "file" else it

        }
