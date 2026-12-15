package com.baidaidai.nativesend

import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.baidaidai.nativesend.data.transfer.network.NetworkEngine
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the real Android ContentResolver and both native HTTPS streaming paths. */
@RunWith(AndroidJUnit4::class)
class NativeSendTransferTest {
    @Test
    fun binaryContentUriRoundTripsOverPinnedHttpsAfterApproval() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val sender =
                NetworkEngine(
                    context = context,
                    scope = scope,
                )
            val receiver =
                NetworkEngine(
                    context = context,
                    scope = scope,
                )
            val source =
                File(
                    File(
                        context.cacheDir,
                        "shared",
                    ).apply {
                        mkdirs()
                    },
                    "native-roundtrip-source.bin",
                )
            val content =
                ByteArray(1_048_579) { index ->
                    (index * 37 + 11).toByte()
                }
            var receivedUri: android.net.Uri? = null
            try {
                source.writeBytes(content)
                val uri =
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.files",
                        source,
                    )
                receiver.start(
                    settings =
                    AppSettings(
                        alias = "Native receiver",
                        port = 53321,
                    ),
                )
                sender.start(
                    settings =
                    AppSettings(
                        alias = "Native sender",
                        port = 53322,
                    ),
                )
                assertTrue(
                    receiver.state.value.error ?: "Receiver failed to start",
                    receiver.state.value.isRunning,
                )
                assertTrue(
                    sender.state.value.error ?: "Sender failed to start",
                    sender.state.value.isRunning,
                )
                val approval =
                    async(Dispatchers.IO) {
                        val request =
                            withTimeout(15_000) {
                                receiver.state
                                    .first {
                                        it.incoming != null
                                    }.incoming!!
                            }
                        assertEquals(
                            content.size.toLong(),
                            request.files.single().size,
                        )
                        receiver.respond(
                            requestId = request.id,
                            accept = true,
                        )
                    }
                withTimeout(30_000) {
                    sender.send(
                        peer =
                        Peer(
                            fingerprint = receiver.state.value.fingerprint,
                            alias = "Native receiver",
                            ip = "127.0.0.1",
                            port = 53321,
                        ),
                        files =
                        listOf(
                            SharedFile(
                                name = "nativesend-instrumented-roundtrip.bin",
                                size = content.size.toLong(),
                                uri = uri.toString(),
                            ),
                        ),
                    )
                }
                approval.await()
                val sent =
                    sender.state.value.transfers
                        .single()
                assertEquals(
                    sent.error,
                    TransferStatus.Completed,
                    sent.status,
                )
                val saved =
                    receiver.state.value.transfers.single {
                        it.direction == Direction.Receive
                    }
                assertEquals(
                    saved.error,
                    TransferStatus.Completed,
                    saved.status,
                )
                receivedUri = android.net.Uri.parse(requireNotNull(saved.uri))
                val actual =
                    context.contentResolver.openInputStream(receivedUri!!)?.use {
                        it.readBytes()
                    }
                assertArrayEquals(
                    content,
                    actual,
                )
            } finally {
                sender.stop()
                receiver.stop()
                scope.cancel()
                receivedUri?.let {
                    context.contentResolver.delete(
                        it,
                        null,
                        null,
                    )
                }
                source.delete()
            }
        }

    @Test
    fun aDifferentCertificateFingerprintCannotUpload() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val sender =
                NetworkEngine(
                    context = context,
                    scope = scope,
                )
            val receiver =
                NetworkEngine(
                    context = context,
                    scope = scope,
                )
            try {
                receiver.start(
                    settings =
                    AppSettings(
                        alias = "Pinned receiver",
                        port = 53323,
                    ),
                )
                sender.start(
                    settings =
                    AppSettings(
                        alias = "Sender",
                        port = 53324,
                    ),
                )
                withTimeout(15_000) {
                    sender.send(
                        peer =
                        Peer(
                            fingerprint = "00".repeat(32),
                            alias = "Wrong identity",
                            ip = "127.0.0.1",
                            port = 53323,
                        ),
                        files =
                        listOf(
                            SharedFile(
                                name = "identity-test.txt",
                                size = 4,
                                text = "test",
                                mimeType = "text/plain",
                            ),
                        ),
                    )
                }
                assertEquals(
                    TransferStatus.Failed,
                    sender.state.value.transfers
                        .single()
                        .status,
                )
                assertTrue(
                    receiver.state.value.transfers
                        .isEmpty(),
                )
                assertEquals(
                    null,
                    receiver.state.value.incoming,
                )
            } finally {
                sender.stop()
                receiver.stop()
                scope.cancel()
            }
        }
}
