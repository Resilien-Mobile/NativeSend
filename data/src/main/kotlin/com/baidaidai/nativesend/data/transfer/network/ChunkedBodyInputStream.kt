package com.baidaidai.nativesend.data.transfer.network

import java.io.IOException
import java.io.InputStream

internal class BodyFormatException(
    message: String,
) : IOException(message)

/** Decodes one HTTP/1.1 chunked body without consuming any following request bytes. */
internal class ChunkedBodyInputStream(
    private val source: InputStream,
    private val limit: Long,
) : InputStream() {
    private var remaining = 0L
    private var decoded = 0L
    private var first = true
    private var finished = false
    private val one = ByteArray(1)

    init {
        require(limit >= 0)
    }

    override fun read(): Int =
        if (
            read(
                buffer = one,
                offset = 0,
                length = 1,
            ) < 0
        ) {
            -1
        } else {
            one[0].toInt() and 0xff
        }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
        if (length == 0) return 0
        if (finished) return -1
        if (remaining == 0L) {
            if (!first) {
                if (source.read() != 13 || source.read() != 10) throw BodyFormatException(message = "分块数据缺少结束符")
            }
            first = false
            val header = line(limit = 1024)
            val hexadecimal = header.substringBefore(';').trim()
            if (hexadecimal.isEmpty() || hexadecimal.length > 16 ||
                !hexadecimal.all {
                    it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F'
                }
            ) {
                throw BodyFormatException(message = "无效的分块长度")
            }
            remaining = hexadecimal.toLongOrNull(16) ?: throw BodyFormatException(message = "分块长度过大")
            if (remaining > limit - decoded) throw BodyFormatException(message = "文件大小与声明不符")
            if (remaining == 0L) {
                var trailerBytes = 0
                while (true) {
                    val trailer = line(limit = 1024)
                    trailerBytes += trailer.length + 2
                    if (trailerBytes > 16_384) throw BodyFormatException(message = "分块尾部过大")
                    if (trailer.isEmpty()) break
                    if (!trailer.contains(':')) throw BodyFormatException(message = "无效的分块尾部")
                }
                finished = true
                return -1
            }
        }
        val count =
            source.read(
                buffer,
                offset,
                minOf(
                    length.toLong(),
                    remaining,
                ).toInt(),
            )
        if (count < 0) throw BodyFormatException(message = "分块内容不完整")
        remaining -= count
        decoded += count
        return count
    }

    private fun line(limit: Int): String {
        val line = StringBuilder()
        while (true) {
            val byte = source.read()
            if (byte < 0) throw BodyFormatException(message = "分块头部不完整")
            if (byte == 13) {
                if (source.read() != 10) throw BodyFormatException(message = "分块头部缺少结束符")
                return line.toString()
            }
            if (byte == 10 || byte < 32 && byte != 9 || byte > 126) throw BodyFormatException(message = "无效的分块头部")
            if (line.length >= limit) throw BodyFormatException(message = "分块头部过大")
            line.append(byte.toChar())
        }
    }

    override fun close() = source.close()
}
