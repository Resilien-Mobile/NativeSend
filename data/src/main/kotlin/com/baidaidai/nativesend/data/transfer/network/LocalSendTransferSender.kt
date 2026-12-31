package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.getOrElse
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.content.TextContent
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 编排发送批次；HTTP 客户端、请求体字节复制与可观察记录由各自组件负责。
 *
 * @param context 提供内容解析器，用于上传时打开本地文件 URI；调用方应传应用 Context。
 * @param applicationScope 承载远端取消请求，使清理不依赖已经结束的单次发送协程。
 * @param protocolCodec 编码本机设备信息、文件清单及 LocalSend 路由。
 * @param httpTransport 执行 HTTP 请求，并管理客户端连接。
 * @param transferStateStore 发布逐文件进度、完成状态及独立清理错误事件。
 * @param diagnostics 只记录脱敏后的网络事件，不收集请求正文或异常文本。
 */
internal class LocalSendTransferSender(
    private val diagnostics: LocalSendDiagnostics,
    private val context: Context,
    private val applicationScope: CoroutineScope,
    private val protocolCodec: LocalSendProtocolCodec,
    private val httpTransport: LocalSendHttpTransport,
    private val transferStateStore: LocalSendTransferStateStore,
) {

    // 正在发送的批次
    private val outgoingTransferSessions = ConcurrentHashMap<String, OutgoingTransferSession>()

    // 批次发送入口
    /**
     * 按批次校验内容、申请接收并串行上传，所有出口均清理本地会话。
     *
     * 接收方未选择的文件记为拒绝并继续处理其余文件；实际上传失败会终止本批次。
     *
     * @param targetPeer 用户选择的 HTTP 接收设备，使用发现或手动注册得到的地址和端口。
     * @param sharedFiles 本次发送的完整内容快照，不能为空且每项大小必须非负；被对端拒绝的项也保留在该清单中。
     * @param receiverPin 接收方要求的 PIN，非空白时仅附加在明文 HTTP 协商请求中。
     * @param onSessionStarted 在 IO 线程发布等待记录后回调本地批次标识，用于关联进度和整批取消。
     * @return 全部成功或对端返回 204 时为 Ok；校验失败、文件拒绝、用户取消或上传失败为 Err。父协程取消在清理后继续传播。
     */
    suspend fun sendFiles(
        targetPeer: Peer,
        sharedFiles: List<SharedFile>,
        receiverPin: String?,
        onSessionStarted: (String) -> Unit,
    ): Result<Unit, TransferError> {

        validateSharedFiles(sharedFiles = sharedFiles)
            .getOrElse {

                return Err(error = it)

            }
        return catchingResult(mapError = ::createSendingError) {

            withContext(context = Dispatchers.IO) {

                sendFileBatch(
                    targetPeer = targetPeer,
                    sharedFiles = sharedFiles,
                    receiverPin = receiverPin,
                    onSessionStarted = onSessionStarted,
                )

            }

        }
            .flatten()
            .onOk {

                diagnostics.recordEvent(message = "发送完成 · ${sharedFiles.size} 个项目")

            }
            .onErr { error ->

                // HTTP 拒绝和用户撤销已在对应步骤记录，底层异常只按类型说明原因。
                if (error.cause != null) {

                    diagnostics.recordFailure(
                        operation = "发送失败",
                        error = error,
                    )

                }

            }

    }

    /**
     * 为已选择的设备登记发送会话，确保协商、上传、取消和异常退出均释放本地资源。
     *
     * @param targetPeer 本批次的 HTTP 接收设备。
     * @param sharedFiles 当前批次完整文件快照，用于登记等待记录和提交清单。
     * @param receiverPin 仅在首次协商时携带的可选 PIN。
     * @param onSessionStarted 在首次请求前交付已登记且可取消的本地批次标识。
     * @return 上传结果或协商、上传失败原因。父协程取消会清理两端会话并继续传播。
     */
    private suspend fun sendFileBatch(
        targetPeer: Peer,
        sharedFiles: List<SharedFile>,
        receiverPin: String?,
        onSessionStarted: (String) -> Unit,
    ): Result<Unit, TransferError> {

        // 在构造包含清单与 PIN 的请求之前完成无正文探测，之后不跨路由重放。
        val httpRoute = httpTransport
            .resolveHttpRoute(targetPeer = targetPeer)
            .getOrElse { error ->

                if (error.cause == null) {

                    diagnostics.recordFailure(
                        operation = "发送路径不可用",
                        error = error,
                    )

                }
                return Err(error = error)

            }
        diagnostics.recordSendingRoute(
            route = httpRoute,
            itemCount = sharedFiles.size,
        )
        val sendingSession = createOutgoingTransferSession(
            targetPeer = targetPeer,
            httpRoute = httpRoute,
        )
        var sendingFailure: TransferError? = null
        return try {

            transferStateStore.addWaitingTransferRecords(
                sessionId = sendingSession.localSessionId,
                peer = targetPeer,
                direction = Direction.Send,
                sharedFiles = sharedFiles,
            )
            catchingResult(mapError = ::createSendingError) {

                // 回调时即可按该批次取消，发出协商请求前会再次检查取消状态。
                onSessionStarted(sendingSession.localSessionId)
                requestFileTransferPreparation(
                    sendingSession = sendingSession,
                    sharedFiles = sharedFiles,
                    receiverPin = receiverPin,
                )
                    .andThen { preparation ->

                        sendPreparedFiles(
                            sendingSession = sendingSession,
                            sharedFiles = sharedFiles,
                            preparation = preparation,
                        )

                    }

            }
                .flatten()
                .onErr { transferError ->

                    sendingFailure = transferError

                }

        } finally {

            outgoingTransferSessions.remove(sendingSession.localSessionId)
            if (!sendingSession.hasFinishedUploadingAcceptedFiles.get()) {

                finishInterruptedBatch(
                    sendingSession = sendingSession,
                    transferError = sendingFailure,
                )

            }

        }

    }

    // 用户取消与引擎停止
    /**
     * 取消指定记录所属批次，并通知接收端释放已经建立的远端会话。
     *
     * @param transferRecordId 本地记录的“批次 ID:文件 ID”；也可只传批次 ID，找到后取消整批请求、结束活动记录并安排远端撤销。
     */
    fun cancelOutgoingTransfer(
        transferRecordId: String
    ) {

        val localSessionId = transferRecordId.substringBefore(delimiter = ':')
        outgoingTransferSessions[localSessionId]
            ?.let { sendingSession ->

                diagnostics.recordEvent(message = "取消发送")
                sendingSession.isCancelled.set(true)
                sendingSession.activeRequestJob?.cancel()
                transferStateStore.finishActiveSessionTransfers(
                    sessionId = localSessionId,
                    finalStatus = TransferStatus.Cancelled,
                )
                scheduleRemoteSessionCancellation(sendingSession = sendingSession)

            }

    }

    /** 引擎停止时取消全部发送批次，实际释放仍由各发送入口的 finally 完成。 */
    fun cancelAllOutgoingTransfers() {

        outgoingTransferSessions.keys
            .forEach { localSessionId ->

                cancelOutgoingTransfer(transferRecordId = localSessionId)

            }

    }

    // 内容校验与本地会话
    /**
     * 在产生会话和界面记录前拒绝空内容或大小未知的文件。
     *
     * @param sharedFiles 尚未创建发送记录的完整清单；至少包含一项且每项大小不能为负。
     * @return 清单可发送时为 Ok；空清单或存在未知大小时为 Err，不创建会话或传输记录。
     */
    private fun validateSharedFiles(
        sharedFiles: List<SharedFile>
    ): Result<Unit, TransferError> = when {

        sharedFiles.isEmpty() -> {

            Err(error = TransferError(message = "请先选择要发送的文件"))

        }
        sharedFiles.any { sharedFile ->

            sharedFile.size < 0

        } -> {

            Err(error = TransferError(message = "无法确定文件大小，请将文件保存到本地后重试"))

        }
        else -> {

            Ok(value = Unit)

        }

    }

    /**
     * 为本次发送分配本地批次 ID，并注册到可取消的发送会话集合。
     *
     * @param targetPeer 接收设备，后续协商、上传及撤销均使用该地址和端口。
     * @param httpRoute 本次发送确认的网络快照，切网后不得重用。
     * @return 具有新 UUID 的本地会话；返回前已加入可取消会话集合，由发送入口最终移除。
     */
    private fun createOutgoingTransferSession(
        targetPeer: Peer,
        httpRoute: LocalSendHttpRoute,
    ): OutgoingTransferSession = OutgoingTransferSession(
        localSessionId = UUID
            .randomUUID()
            .toString(),
        targetPeer = targetPeer,
        httpRoute = httpRoute,
    )
        .also { sendingSession ->

            outgoingTransferSessions[sendingSession.localSessionId] = sendingSession

        }

    // 接收协商与结果解释
    /**
     * 向接收端提交设备与文件清单，读取本次接收会话和各文件上传凭据。
     *
     * @param sendingSession 当前批次；协商请求的 Job 会临时登记到该会话以支持取消。
     * @param sharedFiles 提交给接收方的完整文件清单，用其 ID、名称、大小和类型生成协议元数据。
     * @param receiverPin 对端接收 PIN；null 或空白时不发送 pin 查询参数。
     * @return Ok 携带 204 完成标记或远端会话及接受文件令牌；拒绝、协议解码或请求失败为 Err。
     */
    private suspend fun requestFileTransferPreparation(
        sendingSession: OutgoingTransferSession,
        sharedFiles: List<SharedFile>,
        receiverPin: String?,
    ): Result<OutgoingTransferPreparation, TransferError> {

        val preparationUrl = URLBuilder(
            url = protocolCodec.createPeerRouteUrl(
                targetPeer = sendingSession.targetPeer,
                routeName = "prepare-upload",
            ),
        )
            .apply {

                if (!receiverPin.isNullOrBlank()) {

                    parameters.append(
                        name = "pin",
                        value = receiverPin,
                    )

                }

            }
            .build()
        val preparationBody = JSONObject()
            .put(
                "info",
                protocolCodec.createLocalDeviceInfo(),
            )
            .put(
                "files",
                protocolCodec.createSharedFileMetadata(sharedFiles = sharedFiles),
            )
        val preparationRequest = HttpRequestBuilder()
            .apply {

                url(url = preparationUrl)
                method = HttpMethod.Post
                setBody(
                    body = TextContent(
                        text = preparationBody.toString(),
                        contentType = localSendJsonContentType,
                    ),
                )

            }
        return executeSessionRequest(
            sendingSession = sendingSession,
            httpRequest = preparationRequest,
            readResponse = { httpResponse ->

                decodePreparationResponse(
                    sendingSession = sendingSession,
                    httpResponse = httpResponse,
                )

            },
        )
            .flatten()

    }

    /**
     * 按协议解释协商状态码，拒绝状态直接记录为拒绝而非通过异常控制流程。
     *
     * @param sendingSession 协商所属批次；401、403、409 会将其仍活动的记录标为 Rejected。
     * @param httpResponse prepare-upload 的未消费响应；成功正文只在此处读取，204 无需读取正文。
     * @return 204 返回已完成的 Ok，其他成功响应登记远端会话后返回文件令牌；拒绝或非成功状态为 Err。
     */
    private suspend fun decodePreparationResponse(
        sendingSession: OutgoingTransferSession,
        httpResponse: HttpResponse,
    ): Result<OutgoingTransferPreparation, TransferError> {

        diagnostics.recordHttpStatus(
            operation = "发送协商",
            statusCode = httpResponse.status.value,
        )
        if (httpResponse.status.value == 204) return Ok(value = OutgoingTransferPreparation(isAlreadyCompleted = true))
        val rejectionMessage = when (httpResponse.status.value) {

            401 -> {

                "对方需要 PIN，请在设备菜单中输入 PIN 后重试"

            }
            403 -> {

                "对方拒绝了此次传输"

            }
            409 -> {

                "对方正在处理其他传输，请稍后再试"

            }
            else -> {

                null

            }

        }
        if (rejectionMessage != null) {

            transferStateStore.finishActiveSessionTransfers(
                sessionId = sendingSession.localSessionId,
                finalStatus = TransferStatus.Rejected,
                failureMessage = rejectionMessage,
            )
            return Err(error = TransferError(message = rejectionMessage))

        }
        if (httpResponse.status.value !in 200..299) {

            return Err(error = TransferError(message = "准备传输失败（${httpResponse.status.value}）"))

        }
        val preparationJson = httpTransport.readResponseJson(httpResponse = httpResponse)
        // 先登记远端会话，令牌解析失败或登记后取消时仍能向对端撤销。
        sendingSession.remoteSessionId = preparationJson.getString("sessionId")
        val acceptedFileTokensJson = preparationJson.getJSONObject("files")
        return Ok(
            value = OutgoingTransferPreparation(
                acceptedFileTokens = acceptedFileTokensJson
                    .keys()
                    .asSequence()
                    .associateWith { fileId ->

                        acceptedFileTokensJson.getString(fileId)

                    },
            ),
        )

    }

    // 协商后上传编排
    /**
     * 处理无需上传的协商结果，或按原始清单顺序上传接收方接受的文件。
     *
     * @param sendingSession 当前本地发送会话；普通协商已写入 remoteSessionId，204 会设置上传完成标记并完成所有记录。
     * @param sharedFiles 原始完整清单，仍包含接收方未接受的文件；上传阶段按此顺序处理，并将缺少令牌的项标为拒绝。
     * @param preparation 对端协商结果，204 表示无需上传，否则携带各个已接受文件的上传令牌。
     * @return 无需上传或全部接受文件成功且没有拒绝项时为 Ok；会话已取消、存在拒绝项或上传失败为 Err。
     */
    private suspend fun sendPreparedFiles(
        sendingSession: OutgoingTransferSession,
        sharedFiles: List<SharedFile>,
        preparation: OutgoingTransferPreparation,
    ): Result<Unit, TransferError> {

        ensureOutgoingSessionActive(sendingSession = sendingSession)
            .getOrElse {

                return Err(error = it)

            }
        if (preparation.isAlreadyCompleted) {

            sendingSession.hasFinishedUploadingAcceptedFiles.set(true)
            sharedFiles.forEach { sharedFile ->

                markSentFileCompleted(
                    sendingSession = sendingSession,
                    sharedFile = sharedFile,
                )

            }
            return Ok(value = Unit)

        }
        return uploadAcceptedFiles(
            sendingSession = sendingSession,
            sharedFiles = sharedFiles,
            preparation = preparation,
        )

    }

    /**
     * 逐个发送接受的文件；缺失凭据仅拒绝该文件，真实上传失败终止当前批次。
     *
     * @param sendingSession 已写入远端会话 ID 的批次；每项开始前检查取消，循环结束后设置接受文件已全部上传的标记。
     * @param sharedFiles 包括被拒绝项的原始清单，决定串行上传顺序和逐文件状态更新顺序。
     * @param preparation 按文件 ID 索引的对端上传令牌；未包含令牌的文件只标记拒绝，不上传正文。
     * @return 接受文件全部上传且无拒绝项时为 Ok；遇到上传失败或取消立即返回 Err，否则返回首个拒绝项的 Err。
     */
    private suspend fun uploadAcceptedFiles(
        sendingSession: OutgoingTransferSession,
        sharedFiles: List<SharedFile>,
        preparation: OutgoingTransferPreparation,
    ): Result<Unit, TransferError> {

        var firstRejectedFileError: TransferError? = null
        for (sharedFile in sharedFiles) {

            ensureOutgoingSessionActive(sendingSession = sendingSession)
                .getOrElse {

                    return Err(error = it)

                }
            val uploadToken = preparation.acceptedFileTokens[sharedFile.id]
            if (uploadToken == null) {

                val transferError = markFileRejected(
                    sendingSession = sendingSession,
                    sharedFile = sharedFile,
                )
                if (firstRejectedFileError == null) firstRejectedFileError = transferError
                continue

            }
            uploadAcceptedFile(
                sendingSession = sendingSession,
                sharedFile = sharedFile,
                uploadToken = uploadToken,
            )
                .getOrElse {

                    return Err(error = it)

                }

        }
        sendingSession.hasFinishedUploadingAcceptedFiles.set(true)
        return firstRejectedFileError?.let {

            diagnostics.recordEvent(
                message = "发送结束 · 对方未接收全部项目",
                level = DiagnosticLogLevel.Warning,
            )

            Err(error = it)

        } ?: Ok(value = Unit)

    }

    /**
     * 标记单个文件传输中，将流式正文交给 Ktor，并在成功响应后标为完成。
     *
     * @param sendingSession 文件所属批次，提供目标地址、远端会话 ID 和当前请求的取消入口。
     * @param sharedFile 已被对端接受的单个文件；调用时先标为 Transferring，成功响应且会话未取消后才标为 Completed。
     * @param uploadToken 协商结果中与该文件 ID 对应的临时凭据，不可复用于其他文件。
     * @return 2xx 响应并且会话仍有效时为 Ok；非成功状态、请求失败或期间取消时为 Err。
     */
    private suspend fun uploadAcceptedFile(
        sendingSession: OutgoingTransferSession,
        sharedFile: SharedFile,
        uploadToken: String,
    ): Result<Unit, TransferError> {

        val transferRecordId = "${sendingSession.localSessionId}:${sharedFile.id}"
        transferStateStore.markFileTransferring(transferRecordId = transferRecordId)
        val uploadRequest = createFileUploadRequest(
            sendingSession = sendingSession,
            sharedFile = sharedFile,
            uploadToken = uploadToken,
        )
        return executeSessionRequest(
            sendingSession = sendingSession,
            httpRequest = uploadRequest,
            readResponse = { httpResponse ->

                if (httpResponse.status.value in 200..299) {

                    Ok(value = Unit)

                } else {

                    diagnostics.recordHttpStatus(
                        operation = "上传失败",
                        statusCode = httpResponse.status.value,
                    )
                    Err(error = TransferError(message = "文件发送失败（${httpResponse.status.value}）"))

                }

            },
        )
            .flatten()
            .andThen {

                ensureOutgoingSessionActive(sendingSession = sendingSession)

            }
            .onOk {

                markSentFileCompleted(
                    sendingSession = sendingSession,
                    sharedFile = sharedFile,
                )

            }

    }

    /**
     * 构造含会话、文件与凭据参数的请求，文件字节由独立请求体读取。
     *
     * @param sendingSession 已具有非 null remoteSessionId 的批次，提供 upload 路由与上传会话参数。
     * @param sharedFile 要上传的内容及声明大小；请求体在 Ktor 写入时才打开本地 URI 或文本流。
     * @param uploadToken 对端为该文件签发的 token，写入 URL 查询参数供接收端授权。
     * @return 配置好 POST URL 和流式正文的请求构建器；此时尚未发起网络请求或读取文件。
     */
    private fun createFileUploadRequest(
        sendingSession: OutgoingTransferSession,
        sharedFile: SharedFile,
        uploadToken: String,
    ): HttpRequestBuilder {

        val uploadUrl = URLBuilder(
            url = protocolCodec.createPeerRouteUrl(
                targetPeer = sendingSession.targetPeer,
                routeName = "upload",
            ),
        )
            .apply {

                parameters.append(
                    name = "sessionId",
                    value = requireNotNull(value = sendingSession.remoteSessionId),
                )
                parameters.append(
                    name = "fileId",
                    value = sharedFile.id,
                )
                parameters.append(
                    name = "token",
                    value = uploadToken,
                )

            }
            .build()
        return HttpRequestBuilder()
            .apply {

                url(url = uploadUrl)
                method = HttpMethod.Post
                setBody(
                    body = LocalSendFileUploadContent(
                        context = context,
                        sharedFile = sharedFile,
                        outgoingTransferSession = sendingSession,
                        transferStateStore = transferStateStore,
                    ),
                )

            }

    }

    // 可取消请求资源
    /**
     * 每次串行请求使用独立的结构化子作用域，避免用自建 Job 替换调用协程的父子关系。
     *
     * @param ResponseValue 响应消费回调产生的值类型，可包含尚未展开的领域 Result。
     * @param sendingSession 请求所属批次，登记子 Job 以支持整批取消，并在 finally 中移除该 Job。
     * @param httpRequest 已配置目标路由、方法与正文的单次请求，由 HTTP 层执行。
     * @param readResponse 在响应资源有效期间消费状态或正文；不得把仍需读取的响应流带到回调外。
     * @return Ok 携带回调结果；用户取消批次或请求失败为 Err。父协程取消正常传播。
     */
    private suspend fun <ResponseValue> executeSessionRequest(
        sendingSession: OutgoingTransferSession,
        httpRequest: HttpRequestBuilder,
        readResponse: suspend (HttpResponse) -> ResponseValue,
    ): Result<ResponseValue, TransferError> {

        return try {

            coroutineScope {

                // 先登记后检查，避免用户取消恰好发生在登记前，使请求继续等待对端。
                sendingSession.activeRequestJob = coroutineContext.job
                ensureOutgoingSessionActive(sendingSession = sendingSession)
                    .andThen {

                        httpTransport.executePeerRequest(
                            httpRoute = sendingSession.httpRoute,
                            httpRequest = httpRequest,
                            readResponse = readResponse,
                        )

                    }

            }

        } catch (cancellation: CancellationException) {

            // 只有独立的用户撤销才能作为领域结果返回，外部协程取消必须继续传播。
            currentCoroutineContext()
                .ensureActive()
            when {

                sendingSession.isCancelled.get() -> {

                    Err(error = TransferError(message = "传输已取消"))

                }
                sendingSession.httpRoute.wifiRoute != null &&
                    sendingSession.httpRoute.wifiRoute !== httpTransport.wifiRoute -> {

                    Err(error = TransferError(message = "Wi-Fi 网络已变化，请重新选择设备"))

                }
                else -> {

                    throw cancellation

                }

            }

        } finally {

            sendingSession.activeRequestJob = null

        }

    }

    // 逐文件状态更新
    /**
     * 将未被接收方选择的文件标为拒绝，并返回可上报的领域原因。
     *
     * @param sendingSession 提供本地批次 ID，以定位该文件唯一记录。
     * @param sharedFile 对端协商时未返回令牌的文件，只更新此项为 Rejected。
     * @return 与记录拒绝原因一致的 TransferError，用于批次最终报告首个拒绝项。
     */
    private fun markFileRejected(
        sendingSession: OutgoingTransferSession,
        sharedFile: SharedFile,
    ): TransferError {

        val transferError = TransferError(message = "对方未接收此文件")
        transferStateStore.markFileRejected(
            transferRecordId = "${sendingSession.localSessionId}:${sharedFile.id}",
            rejectionMessage = transferError.message,
        )
        return transferError

    }

    /**
     * 以声明大小结束单个发送记录，进度只在收到成功响应后达到完成状态。
     *
     * @param sendingSession 提供要完成记录的批次 ID；不会结束该批次的其他文件。
     * @param sharedFile 已收到成功上传响应或 204 完成结果的文件，完成字节数取其声明大小。
     */
    private fun markSentFileCompleted(
        sendingSession: OutgoingTransferSession,
        sharedFile: SharedFile,
    ) {

        transferStateStore.markSentFileCompleted(
            transferRecordId = "${sendingSession.localSessionId}:${sharedFile.id}",
            totalBytes = sharedFile.size,
        )

    }

    // 批次失败、远端撤销与资源释放
    /**
     * 让后续步骤以领域失败退出已取消批次，不向调用者抛出取消异常。
     *
     * @param sendingSession 待检查的当前批次，仅读取取消标记而不修改会话。
     * @return 尚未取消时为 Ok；已取消时为包含“传输已取消”的 Err，供后续步骤提前返回。
     */
    private fun ensureOutgoingSessionActive(
        sendingSession: OutgoingTransferSession
    ): Result<Unit, TransferError> =
        if (sendingSession.isCancelled.get()) {

            Err(error = TransferError(message = "传输已取消"))

        } else {

            Ok(value = Unit)

        }

    /**
     * 结束尚未完成的文件并请求远端清理，已完成和已拒绝记录不被覆盖。
     *
     * @param sendingSession 已退出上传管线但还未完整提交的批次。
     * @param transferError 正常返回的领域失败；协程取消等提前退出没有领域失败，按取消结束活动记录。
     */
    private fun finishInterruptedBatch(
        sendingSession: OutgoingTransferSession,
        transferError: TransferError?,
    ) {

        val isCancelled = transferError == null || sendingSession.isCancelled.get()
        transferStateStore.finishActiveSessionTransfers(
            sessionId = sendingSession.localSessionId,
            finalStatus = if (isCancelled) TransferStatus.Cancelled else TransferStatus.Failed,
            failureMessage = transferError?.message,
        )
        scheduleRemoteSessionCancellation(
            sendingSession = sendingSession,
            originalTransferError = transferError,
        )

    }

    /**
     * 仅撤销尚未完成上传的远端会话且最多安排一次；清理失败附加到原始 cause。
     *
     * @param sendingSession 尚未完成上传且已取得远端 ID 的批次；原子标记保证最多安排一次远端取消。
     * @param originalTransferError 导致撤销的原始失败；有 cause 时附加清理异常，否则将清理失败作为独立错误事件发布。
     */
    private fun scheduleRemoteSessionCancellation(
        sendingSession: OutgoingTransferSession,
        originalTransferError: TransferError? = null,
    ) {

        if (sendingSession.hasFinishedUploadingAcceptedFiles.get()) return
        val remoteSessionId = sendingSession.remoteSessionId ?: return
        val isFirstCancellationRequest = sendingSession.isRemoteCancellationRequested.compareAndSet(
            false,
            true,
        )
        if (!isFirstCancellationRequest) return
        applicationScope.launch(context = Dispatchers.IO) {

            requestRemoteSessionCancellation(
                sendingSession = sendingSession,
                remoteSessionId = remoteSessionId,
            )
                .onErr { cleanupError ->

                    val originalFailureCause = originalTransferError?.cause
                    if (originalFailureCause != null) {

                        cleanupError.cause?.let {

                            if (originalFailureCause !== it) originalFailureCause.addSuppressed(it)

                        }

                    } else {

                        transferStateStore.reportTransferError(transferError = cleanupError)

                    }

                }

        }

    }

    /**
     * 构造取消请求并用自有临时客户端确认撤销；引擎停止后也不会重新创建共享客户端。
     *
     * @param sendingSession 提供需要撤销的接收设备地址和路由，不使用已取消批次的请求 Job。
     * @param remoteSessionId 接收方协商时签发的会话 ID，作为 cancel 路由的 sessionId 参数。
     * @return 对端确认 2xx 且临时客户端完成关闭时为 Ok；请求、响应校验或资源关闭失败时为 Err。
     */
    private suspend fun requestRemoteSessionCancellation(
        sendingSession: OutgoingTransferSession,
        remoteSessionId: String,
    ): Result<Unit, TransferError> = catchingResult(
        mapError = { error ->

            TransferError(
                message = "无法通知对方取消传输",
                cause = error,
            )

        },
    ) {

        val cancellationUrl = URLBuilder(
            url = protocolCodec.createPeerRouteUrl(
                targetPeer = sendingSession.targetPeer,
                routeName = "cancel",
            ),
        )
            .apply {

                parameters.append(
                    name = "sessionId",
                    value = remoteSessionId,
                )

            }
            .build()
        val cancellationRequest = HttpRequestBuilder()
            .apply {

                url(url = cancellationUrl)
                method = HttpMethod.Post
                setBody(body = ByteArray(size = 0))

            }
        httpTransport.executePeerCleanupRequest(
            httpRoute = sendingSession.httpRoute,
            httpRequest = cancellationRequest,
        ) { httpResponse ->

            check(httpResponse.status.value in 200..299) {

                "取消传输请求失败（${httpResponse.status.value}）"

            }

        }

    }
        .flatten()

    /**
     * 将请求体 I/O 适配失败还原成原领域对象，其余异常保留 cause 后返回。
     *
     * @param error 请求或正文写入捕获的原因；TransferBodyIOException 会还原其已封装的领域错误。
     * @return 可向上返回的 TransferError；其他异常保留原始 cause，消息为空时使用发送失败文案。
     */
    private fun createSendingError(
        error: Throwable
    ): TransferError =
        (error as? TransferBodyIOException)?.transferError ?: TransferError(
            message = error.message ?: "发送失败",
            cause = error,
        )

}
