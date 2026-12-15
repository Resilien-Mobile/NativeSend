package com.baidaidai.nativesend

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.baidaidai.nativesend.data.transfer.network.NetworkEngine
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real HTTP requests prove that only explicitly enabled automatic modes bypass approval. */
@RunWith(AndroidJUnit4::class)
class NativeSendAutoReceiveTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun automaticSaveReceivesAndPublishesBinaryWithoutAPrompt() =
        runBlocking {
            withReceiver(
                settings =
                AppSettings(
                    alias = "Auto-save test",
                    port = 53325,
                    isAutoSaveEnabled = true,
                ),
            ) { fixture ->
                fixture.receiveWithoutApproval(label = "auto-save")
            }
        }

    @Test
    fun foregroundServerReceivesAutomaticallyWhenStandaloneAutoSaveIsOff() =
        runBlocking {
            withReceiver(
                settings =
                AppSettings(
                    alias = "Server test",
                    port = 53326,
                    isAutoSaveEnabled = false,
                    isForegroundServiceEnabled = true,
                ),
            ) { fixture ->
                fixture.receiveWithoutApproval(label = "foreground-server")
            }
        }

    @Test
    fun anEmptyFileStillPublishesExactlyOneCompletionEvent() =
        runBlocking {
            withReceiver(
                settings =
                AppSettings(
                    alias = "Empty file test",
                    port = 53331,
                    isAutoSaveEnabled = true,
                ),
            ) { fixture ->
                val payload = byteArrayOf()
                val prepared = fixture.prepare(payload = payload)
                assertEquals(
                    200,
                    prepared.first,
                )
                fixture.uploadAndVerify(
                    prepared = prepared.second!!,
                    payload = payload,
                )
            }
        }

    @Test
    fun defaultReceptionStillWaitsForAnExplicitAnswer() =
        runBlocking {
            withReceiver(
                settings =
                AppSettings(
                    alias = "Manual test",
                    port = 53327,
                ),
            ) { fixture ->
                val payload =
                    byteArrayOf(
                        1,
                        2,
                        3,
                    )
                val pending =
                    async(Dispatchers.IO) {
                        fixture.prepare(payload = payload)
                    }
                val request =
                    withTimeout(5_000) {
                        fixture.engine.state
                            .first {
                                it.incoming != null
                            }.incoming!!
                    }
                assertFalse(
                    "Manual reception must remain pending until the user responds",
                    pending.isCompleted,
                )
                assertTrue(
                    fixture.engine.state.value.transfers
                        .isEmpty(),
                )
                fixture.engine.respond(
                    requestId = request.id,
                    accept = false,
                )
                assertEquals(
                    403,
                    pending.await().first,
                )
                assertNull(fixture.engine.state.value.incoming)
                assertNull(
                    withTimeoutOrNull(100) {
                        fixture.engine.receivedFiles.first()
                    },
                )
            }
        }

    @Test
    fun enablingAutomaticSaveAcceptsTheAlreadyPendingRequest() =
        runBlocking {
            val settings =
                AppSettings(
                    alias = "Toggle test",
                    port = 53328,
                )
            withReceiver(settings = settings) { fixture ->
                val payload = "accept after explicit switch".toByteArray()
                val pending =
                    async(Dispatchers.IO) {
                        fixture.prepare(payload = payload)
                    }
                withTimeout(5_000) {
                    fixture.engine.state.first {
                        it.incoming != null
                    }
                }
                assertFalse(pending.isCompleted)
                fixture.engine.updateSettings(settings = settings.copy(isAutoSaveEnabled = true))
                val prepared = pending.await()
                assertEquals(
                    200,
                    prepared.first,
                )
                assertNull(fixture.engine.state.value.incoming)
                fixture.uploadAndVerify(
                    prepared = prepared.second!!,
                    payload = payload,
                )
            }
        }

    @Test
    fun pausingReceptionRejectsEvenAnAutomaticServer() =
        runBlocking {
            withReceiver(
                settings =
                AppSettings(
                    alias = "Paused test",
                    port = 53329,
                    isReceiveEnabled = false,
                    isAutoSaveEnabled = true,
                    isForegroundServiceEnabled = true,
                ),
            ) { fixture ->
                assertEquals(
                    403,
                    fixture.prepare(payload = byteArrayOf(42)).first,
                )
                assertNull(fixture.engine.state.value.incoming)
                assertTrue(
                    fixture.engine.state.value.transfers
                        .isEmpty(),
                )
                assertNull(
                    withTimeoutOrNull(100) {
                        fixture.engine.receivedFiles.first()
                    },
                )
            }
        }

    private suspend fun withReceiver(
        settings: AppSettings,
        block: suspend (ReceiverFixture) -> Unit,
    ) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine =
            NetworkEngine(
                context = context,
                scope = scope,
            )
        var fixture: ReceiverFixture? = null
        try {
            engine.start(settings = settings)
            assertTrue(
                engine.state.value.error ?: "Receiver did not start",
                engine.state.value.isRunning,
            )
            fixture =
                ReceiverFixture(
                    engine = engine,
                    port = settings.port,
                )
            block(fixture)
        } finally {
            engine.stop()
            scope.cancel()
            fixture?.savedUris?.forEach {
                context.contentResolver.delete(
                    it,
                    null,
                    null,
                )
            }
        }
    }

    private inner class ReceiverFixture(
        val engine: NetworkEngine,
        private val port: Int,
    ) {
        private val fileId = UUID.randomUUID().toString()
        val savedUris = mutableListOf<Uri>()
        private val expectedFingerprint = engine.state.value.fingerprint
        private val trust =
            object : X509TrustManager {
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

                override fun checkClientTrusted(
                    chain: Array<out X509Certificate>?,
                    authType: String?,
                ) = Unit

                override fun checkServerTrusted(
                    chain: Array<out X509Certificate>?,
                    authType: String?,
                ) {
                    if (
                        chain.isNullOrEmpty() ||
                        MessageDigest.getInstance("SHA-256").digest(chain.first().encoded).joinToString("") {
                            "%02x".format(it)
                        } != expectedFingerprint
                    ) {
                        throw CertificateException("Unexpected test receiver certificate")
                    }
                }
            }
        private val tls =
            SSLContext.getInstance("TLS").apply {
                init(
                    null,
                    arrayOf(trust),
                    SecureRandom(),
                )
            }
        private val client =
            OkHttpClient
                .Builder()
                .sslSocketFactory(
                    tls.socketFactory,
                    trust,
                ).hostnameVerifier { _, _ ->
                    true
                }.connectTimeout(
                    3,
                    TimeUnit.SECONDS,
                ).readTimeout(
                    10,
                    TimeUnit.SECONDS,
                ).retryOnConnectionFailure(false)
                .build()

        fun prepare(payload: ByteArray): Pair<Int, JSONObject?> {
            val file =
                JSONObject()
                    .put(
                        "id",
                        fileId,
                    ).put(
                        "fileName",
                        "nativesend-auto-test-$fileId.bin",
                    ).put(
                        "size",
                        payload.size,
                    ).put(
                        "fileType",
                        "application/octet-stream",
                    )
            val info =
                JSONObject()
                    .put(
                        "alias",
                        "Auto-save instrumentation sender",
                    ).put(
                        "version",
                        "2.2",
                    ).put(
                        "fingerprint",
                        "instrumented-peer",
                    ).put(
                        "port",
                        53330,
                    ).put(
                        "protocol",
                        "https",
                    ).put(
                        "deviceType",
                        "desktop",
                    )
            val body =
                JSONObject()
                    .put(
                        "info",
                        info,
                    ).put(
                        "files",
                        JSONObject().put(
                            fileId,
                            file,
                        ),
                    )
            return execute(
                route = "prepare-upload",
                bytes = body.toString().toByteArray(),
                mime = "application/json",
            )
        }

        suspend fun receiveWithoutApproval(label: String) {
            val payload =
                ByteArray(65_541) { index ->
                    (index * 17 + label.length).toByte()
                }
            val prepared = prepare(payload = payload)
            assertEquals(
                "Automatic mode must answer without invoking respond()",
                200,
                prepared.first,
            )
            assertNull(engine.state.value.incoming)
            uploadAndVerify(
                prepared = prepared.second!!,
                payload = payload,
            )
        }

        suspend fun uploadAndVerify(
            prepared: JSONObject,
            payload: ByteArray,
        ) {
            val sessionId = prepared.getString("sessionId")
            val token = prepared.getJSONObject("files").getString(fileId)
            val upload =
                execute(
                    route = "upload?sessionId=$sessionId&fileId=$fileId&token=$token",
                    bytes = payload,
                )
            assertEquals(
                200,
                upload.first,
            )
            val record =
                engine.state.value.transfers
                    .single()
            assertEquals(
                record.error,
                TransferStatus.Completed,
                record.status,
            )
            assertEquals(
                payload.size.toLong(),
                record.transferredBytes,
            )
            assertNull(engine.state.value.incoming)
            val uri = Uri.parse(requireNotNull(record.uri))
            savedUris += uri
            assertArrayEquals(
                payload,
                context.contentResolver.openInputStream(uri)?.use {
                    it.readBytes()
                },
            )
            assertEquals(
                record,
                withTimeout(1_000) {
                    engine.receivedFiles.first()
                },
            )
            assertNull(
                "A completion event must not replay",
                withTimeoutOrNull(100) {
                    engine.receivedFiles.first()
                },
            )
        }

        private fun execute(
            route: String,
            bytes: ByteArray,
            mime: String = "application/octet-stream",
        ): Pair<Int, JSONObject?> {
            val request =
                Request
                    .Builder()
                    .url("https://127.0.0.1:$port/api/localsend/v2/$route")
                    .post(bytes.toRequestBody(mime.toMediaType()))
                    .build()
            return client.newCall(request).execute().use { response ->
                val value = response.body?.string().orEmpty()
                response.code to if (value.isNotBlank()) JSONObject(value) else null
            }
        }
    }
}
