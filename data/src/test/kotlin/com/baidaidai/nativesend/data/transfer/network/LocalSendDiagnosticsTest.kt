package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.data.diagnostic.repository.InMemoryDiagnosticLogRepository
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证排查信息保留故障阶段和响应状态，不带出网络报文或文件隐私。 */
class LocalSendDiagnosticsTest {

    private val repository = InMemoryDiagnosticLogRepository()
    private val diagnostics = LocalSendDiagnostics(repository = repository)
    private val entries = repository.observeEntries()

    /** 对端返回的错误和平台异常都可能含请求地址、凭据或本机文件路径。 */
    @Test
    fun timeoutUsesOnlyTheFailureCategory() {

        diagnostics.recordFailure(
            operation = "发送失败",
            error = TransferError(
                title = "private-title",
                message = "http://192.168.1.2/upload?token=private-token&pin=1234",
                cause = SocketTimeoutException("content://files/private.txt"),
            ),
        )
        val entry = entries.value.single()
        assertEquals(DiagnosticLogLevel.Error, entry.level)
        assertEquals("发送失败 · 连接或读取超时", entry.message)

    }

    /** 外部请求不能通过伪造路径污染日志，频繁的只读探测也不单独生成记录。 */
    @Test
    fun ignoresUnrecognizedPathsAndInfoProbes() {

        for (route in listOf("upload?token=secret", "user-input\nregister", "info")) {

            diagnostics.recordIncomingResponse(
                routeName = route,
                statusCode = 404,
            )

        }
        assertTrue(entries.value.isEmpty())

    }

    /** 区分内联文本保存、审批冲突和接收故障，保留排查所需的 HTTP 状态。 */
    @Test
    fun incomingResponsesDistinguishConflictsFromStorageFailures() {

        diagnostics.recordIncomingResponse(
            routeName = "prepare-upload",
            statusCode = 204,
        )
        diagnostics.recordIncomingResponse(
            routeName = "prepare-upload",
            statusCode = 409,
        )
        diagnostics.recordIncomingResponse(
            routeName = "upload",
            statusCode = 500,
        )
        val (upload, conflict, inlineText) = entries.value
        assertEquals(DiagnosticLogLevel.Info, inlineText.level)
        assertTrue(inlineText.message.contains("文本"))
        assertEquals(DiagnosticLogLevel.Warning, conflict.level)
        assertTrue(conflict.message.contains("409"))
        assertEquals(DiagnosticLogLevel.Error, upload.level)
        assertTrue(upload.message.contains("500"))

    }

}
