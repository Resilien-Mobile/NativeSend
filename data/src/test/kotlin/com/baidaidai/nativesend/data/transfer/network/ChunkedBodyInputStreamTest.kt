package com.baidaidai.nativesend.data.transfer.network

import java.io.ByteArrayInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ChunkedBodyInputStreamTest {
    @Test
    fun decodesBinaryChunksAndStopsBeforeNextRequest() {
        val binary =
            byteArrayOf(
                0,
                1,
                13,
                10,
                -1,
            )
        val encoded =
            "2;ignored=yes\r\n".toByteArray() +
                binary.copyOfRange(
                    0,
                    2,
                ) + "\r\n3\r\n".toByteArray() +
                binary.copyOfRange(
                    2,
                    5,
                ) + "\r\n0\r\nX-Checksum: ignored\r\n\r\nNEXT".toByteArray()
        val raw = ByteArrayInputStream(encoded)
        assertArrayEquals(
            binary,
            ChunkedBodyInputStream(
                source = raw,
                limit = 5,
            ).readBytes(),
        )
        assertEquals(
            'N'.code,
            raw.read(),
        )
    }

    @Test
    fun emptyBodyAndRepeatedEndReads() {
        val input =
            ChunkedBodyInputStream(
                source = ByteArrayInputStream("0\r\n\r\n".toByteArray()),
                limit = 0,
            )
        assertEquals(
            -1,
            input.read(),
        )
        assertEquals(
            -1,
            input.read(),
        )
    }

    @Test
    fun preventsDeclaredSizeOverrunsAndArithmeticOverflow() {
        for (
        body in listOf(
            "6\r\nabcdef\r\n0\r\n\r\n",
            "ffffffffffffffff\r\n",
            "8000000000000000\r\n",
        )
        ) {
            assertThrows(BodyFormatException::class.java) {
                ChunkedBodyInputStream(
                    source = ByteArrayInputStream(body.toByteArray()),
                    limit = 5,
                ).readBytes()
            }
        }
    }

    @Test
    fun rejectsMalformedHeadersAndTruncatedChunks() {
        for (
        body in listOf(
            "z\r\n",
            "1\nx\r\n0\r\n\r\n",
            "3\r\nx",
            "1\r\nx!!",
            "1\r\nx\r\n0\r\nmissing-colon\r\n\r\n",
        )
        ) {
            assertThrows(BodyFormatException::class.java) {
                ChunkedBodyInputStream(
                    source = ByteArrayInputStream(body.toByteArray()),
                    limit = 10,
                ).readBytes()
            }
        }
    }

    @Test
    fun boundsChunkHeadersAndTrailers() {
        for (
        body in listOf(
            "1;" + "a".repeat(1024) + "\r\nx\r\n0\r\n\r\n",
            "0\r\n" + "X: y\r\n".repeat(3000) + "\r\n",
        )
        ) {
            assertThrows(BodyFormatException::class.java) {
                ChunkedBodyInputStream(
                    source = ByteArrayInputStream(body.toByteArray()),
                    limit = 10,
                ).readBytes()
            }
        }
    }
}
