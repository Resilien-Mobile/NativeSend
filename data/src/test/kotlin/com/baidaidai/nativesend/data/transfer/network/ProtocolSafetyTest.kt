package com.baidaidai.nativesend.data.transfer.network

import java.security.PublicKey
import java.security.cert.Certificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ProtocolSafetyTest {
    @Test
    fun stripsUnixAndWindowsTraversalToBasename() {
        assertEquals(
            "photo.jpg",
            safeFileName(name = "../../private/photo.jpg"),
        )
        assertEquals(
            "document.pdf",
            safeFileName(name = "C:\\users\\documents\\document.pdf"),
        )
        assertEquals(
            "file",
            safeFileName(name = "../.."),
        )
        assertEquals(
            "file",
            safeFileName(name = "/"),
        )
    }

    @Test
    fun replacesControlCharactersAndReservedNameCharacters() {
        assertEquals(
            "a_b__c_.txt",
            safeFileName(name = "a\nb:*c?.txt"),
        )
        assertFalse(safeFileName(name = "report\u0000.txt").contains('\u0000'))
        assertEquals(
            220,
            safeFileName(name = "a".repeat(1000)).length,
        )
    }

    @Test
    fun certificateFingerprintUsesSha256OfDerBytes() {
        val certificate =
            object : Certificate("test") {
                override fun getEncoded() = "abc".toByteArray()

                override fun verify(key: PublicKey?) = Unit

                override fun verify(
                    key: PublicKey?,
                    provider: String?,
                ) = Unit

                override fun getPublicKey(): PublicKey? = null

                override fun toString() = "Test certificate bytes"
            }
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            certificateFingerprint(certificate = certificate),
        )
    }

    @Test
    fun normalizesCertificateFingerprintsWithoutChangingBytes() {
        assertEquals(
            "aabbcc12",
            normalizedFingerprint(value = "AA:BB:CC:12"),
        )
    }
}
