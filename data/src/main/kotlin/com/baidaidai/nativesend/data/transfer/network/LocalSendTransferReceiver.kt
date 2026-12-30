package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.fold
import com.github.michaelbull.result.onErr
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

private const val MAX_INCOMING_FILES_PER_SESSION = 500
private const val MAX_INCOMING_FILE_ID_LENGTH = 256
private const val MAX_INCOMING_FILE_NAME_LENGTH = 4096
private const val RECEIVING_SESSION_CLEANUP_INTERVAL_MILLIS = 30_000L
private val incomingChecksumPattern = Regex(pattern = "[0-9a-f]{64}")

/**
 * 管理接收审批、临时凭据与逐文件会话状态，将正文写入交给独立文件写入器。
 *
 * @param applicationScope 承载接收会话过期检查，生命周期由引擎启动和停止控制。
 * @param protocolCodec 解析请求元数据并生成 LocalSend 状态响应。
 * @param transferStateStore 发布审批请求、逐文件记录、已收到文件和独立错误事件。
 * @param incomingFileWriter 在授权成功后流式保存正文并验证长度和校验值。
 * @param loadAppSettings 每次审批或接收策略检查时读取最新设置，支持运行中开关自动保存和接收。
 */
internal class LocalSendTransferReceiver(
    private val applicationScope: CoroutineScope,
    private val protocolCodec: LocalSendProtocolCodec,
    private val transferStateStore: LocalSendTransferStateStore,
    private val incomingFileWriter: LocalSendIncomingFileWriter,
    private val loadAppSettings: () -> AppSettings,
) {

    // 会话锁串行化审批、批次登记与单文件占用，流读写和关闭均不持锁。
    private val receivingSessionLock = Any()
    private val receivingSessions = ConcurrentHashMap<String, IncomingTransferSession>()
    private var isAcceptingIncomingTransfers = true

    // 过期回收任务
    private var sessionExpirationJob: Job? = null

    // 接收协商与文件上传入口
    /**
     * 解码发送清单并等待审批，接受后建立记录并向发送方返回会话与文件令牌。
     *
     * @param httpRequest prepare-upload 请求；正文包含发送端身份及文件清单，真实来源 IP 用于后续上传授权。
     * @return 接受文件后返回包含会话和逐文件令牌的 200 响应；完整短文本提交后返回 204，拒绝或超时为 403，已有批次为 409。
     */
    suspend fun prepareIncomingTransfer(
        httpRequest: LocalSendHttpRequest
    ): LocalSendHttpResponse {

        if (!loadAppSettings()
                .isReceiveEnabled) {

            return protocolCodec.createErrorResponse(
                statusCode = 403,
                errorMessage = "已暂停接收",
            )

        }
        // info.protocol 描述发送方自己的监听方式。当前请求已通过本机的 HTTP 端口到达。
        val requestMetadata = protocolCodec.readRequestJson(httpRequest = httpRequest)
        val sendingDeviceInfo = requestMetadata.getJSONObject("info")
        val receivingSession = decodeIncomingTransferSession(
            sendingPeer = protocolCodec.decodePeerInfo(
                deviceInfo = sendingDeviceInfo,
                remoteIpAddress = httpRequest.remoteIpAddress,
            ),
            rawFileMetadata = requestMetadata.getJSONObject("files"),
        )
        publishReceivingSessionOrReject(receivingSession = receivingSession)
            ?.let { rejectionResponse ->

                return rejectionResponse

            }
        // 只将允许 HTTP 回传的设备加入附近设备列表，不影响本次接收审批。
        if (protocolCodec.supportsHttp(deviceInfo = sendingDeviceInfo)) {

            transferStateStore.rememberDiscoveredPeer(discoveredPeer = receivingSession.sendingPeer)

        }
        val isAccepted = awaitIncomingTransferApproval(receivingSession = receivingSession)
        if (!isAccepted || !registerApprovedTransferRecords(receivingSession = receivingSession)) {

            cancelReceivingSession(receivingSession = receivingSession)
            return protocolCodec.createErrorResponse(
                statusCode = 403,
                errorMessage = "接收方拒绝或请求已超时",
            )

        }
        saveApprovedInlineCharacters(receivingSession = receivingSession)
            ?.let { inlineCharactersResponse ->

                return inlineCharactersResponse

            }
        return createAcceptedSessionResponse(receivingSession = receivingSession)

    }

    /**
     * 校验文件上传的会话、审批、来源和令牌，只向写入器交付一次被授权的文件。
     *
     * @param httpRequest upload 请求，需提供有效 sessionId、fileId、token 和原发送端 IP；正文仅在取得独占上传资格后读取。
     * @return 保存完成并发布收到文件事件后返回 200；授权失败为 403、文件不存在为 400、重复上传为 409，写入失败按原因映射错误响应。
     */
    suspend fun receiveUploadedFile(
        httpRequest: LocalSendHttpRequest
    ): LocalSendHttpResponse {

        val sessionId = protocolCodec.requireQueryParameter(
            httpRequest = httpRequest,
            parameterName = "sessionId",
        )
        val sharedFileId = protocolCodec.requireQueryParameter(
            httpRequest = httpRequest,
            parameterName = "fileId",
        )
        val uploadToken = protocolCodec.requireQueryParameter(
            httpRequest = httpRequest,
            parameterName = "token",
        )
        val receivingSession = receivingSessions[sessionId]
            ?: return protocolCodec.createErrorResponse(
                statusCode = 403,
                errorMessage = "无效会话",
            )
        if (!isAuthorizedUpload(
                receivingSession = receivingSession,
                httpRequest = httpRequest,
                sharedFileId = sharedFileId,
                uploadToken = uploadToken,
            )
        ) {

            return protocolCodec.createErrorResponse(
                statusCode = 403,
                errorMessage = "来源或令牌无效",
            )

        }
        val sharedFile = receivingSession.sharedFiles[sharedFileId]
            ?: return protocolCodec.createErrorResponse(
                statusCode = 400,
                errorMessage = "文件不存在",
            )
        if (!claimIncomingFileUpload(
                receivingSession = receivingSession,
                sharedFileId = sharedFileId,
            )
        ) {

            return protocolCodec.createErrorResponse(
                statusCode = 409,
                errorMessage = "文件正在上传或已经完成",
            )

        }
        return saveClaimedFile(
            receivingSession = receivingSession,
            sharedFileId = sharedFileId,
            createSuccessResponse = {

                protocolCodec.createJsonResponse(statusCode = 200)

            },
        ) { transferRecordId ->

            incomingFileWriter.receiveAndSaveFile(
                incomingFileUpload = IncomingFileUpload(
                    receivingSession = receivingSession,
                    sharedFile = sharedFile,
                    httpRequest = httpRequest,
                    transferRecordId = transferRecordId,
                ),
            )

        }

    }

    // 远端取消与用户审批
    /**
     * 仅允许会话原始 IP 撤销接收请求，防止无关设备结束正在接收的批次。
     *
     * @param httpRequest 带 sessionId 的 cancel 请求，来源 IP 必须与该会话最初的发送端一致。
     * @return 撤销审批、活动输入流及未结束记录后返回 200；会话不存在或来源不符时返回 403。
     */
    fun cancelIncomingTransferRequest(
        httpRequest: LocalSendHttpRequest
    ): LocalSendHttpResponse {

        val sessionId = protocolCodec.requireQueryParameter(
            httpRequest = httpRequest,
            parameterName = "sessionId",
        )
        val receivingSession = receivingSessions[sessionId]
            ?: return protocolCodec.createErrorResponse(
                statusCode = 403,
                errorMessage = "无效会话",
            )
        if (receivingSession.sendingPeer.ip != httpRequest.remoteIpAddress) {

            return protocolCodec.createErrorResponse(
                statusCode = 403,
                errorMessage = "无效来源",
            )

        }
        cancelReceivingSession(receivingSession = receivingSession)
        return protocolCodec.createJsonResponse(statusCode = 200)

    }

    /**
     * 提交一次性审批决定。拒绝时立即移除请求，接受时与等待记录一起交接。
     *
     * @param requestId 待审批接收会话 ID；仅第一次完成审批有效。
     * @param isAccepted true 允许后续文件上传，false 拒绝整个批次；已完成的审批不会被覆写。
     */
    fun respondToIncomingTransfer(
        requestId: String,
        isAccepted: Boolean,
    ) {

        val pendingSession = receivingSessions[requestId] ?: return
        if (pendingSession.approvalDecision.complete(value = isAccepted) && !isAccepted) {

            transferStateStore.clearIncomingTransferRequest(requestId = requestId)

        }

    }

    /**
     * 根据本机会话或单文件记录标识定位接收批次，并撤销该批次所有活动文件。
     *
     * @param transferRecordId 本机会话 ID 或“会话 ID:文件 ID”记录标识，无法定位会话时忽略。
     */
    fun cancelIncomingTransfer(
        transferRecordId: String
    ) {

        val sessionId = transferRecordId.substringBefore(delimiter = ':')
        receivingSessions[sessionId]
            ?.let { receivingSession ->

                cancelReceivingSession(receivingSession = receivingSession)

            }

    }

    // 接收策略与会话生命周期
    /**
     * 与发布审批使用同一把锁，使关闭接收或启用自动保存不会漏掉刚到达的请求。
     *
     * @param appSettings 最新接收设置；关闭接收会拒绝所有未完成审批，启用自动保存会接受这些审批，已完成审批保持不变。
     */
    fun syncReceivingPolicy(
        appSettings: AppSettings
    ) {

        synchronized(receivingSessionLock) {

            receivingSessions.values
                .filter {

                    !it.approvalDecision.isCompleted

                }
                .forEach { receivingSession ->

                    when {

                        !appSettings.isReceiveEnabled -> {

                            respondToIncomingTransfer(
                                requestId = receivingSession.sessionId,
                                isAccepted = false,
                            )

                        }
                        appSettings.shouldSaveAutomatically -> {

                            respondToIncomingTransfer(
                                requestId = receivingSession.sessionId,
                                isAccepted = true,
                            )

                        }

                    }

                }

        }

    }

    /** 恢复会话注册并建立唯一过期回收任务，定期关闭没有字节活动的接收批次。 */
    fun startSessionExpiration() {

        synchronized(receivingSessionLock) {

            isAcceptingIncomingTransfers = true

        }
        sessionExpirationJob?.cancel()
        sessionExpirationJob = applicationScope.launch(context = Dispatchers.IO) {

            while (isActive) {

                delay(timeMillis = RECEIVING_SESSION_CLEANUP_INTERVAL_MILLIS)
                val currentTimeMillis = System.currentTimeMillis()
                receivingSessions.values
                    .filter { receivingSession ->

                        currentTimeMillis - receivingSession.lastActivityTimeMillis >
                            LOCAL_SEND_RECEIVING_SESSION_EXPIRATION_MILLIS

                    }
                    .forEach { receivingSession ->

                        cancelReceivingSession(receivingSession = receivingSession)

                    }

            }

        }

    }

    /** 停止过期任务并撤销全部会话，关闭活动输入流以唤醒阻塞的文件读取。 */
    fun stopReceiving() {

        val sessionsToCancel = synchronized(receivingSessionLock) {

            isAcceptingIncomingTransfers = false
            receivingSessions.values.toList()

        }
        sessionExpirationJob?.cancel()
        sessionExpirationJob = null
        sessionsToCancel.forEach { receivingSession ->

            cancelReceivingSession(receivingSession = receivingSession)

        }

    }

    // 请求清单解码与校验
    /**
     * 从有限 JSON 清单创建独立接收会话，源地址使用真实 HTTP 连接来源。
     *
     * @param sendingPeer 地址取自实际 HTTP 连接的发送设备。
     * @param rawFileMetadata 协商请求中以文件标识为键的 files 对象。
     * @return 新的未登记接收会话，包含校验后的文件清单、可选摘要和每项独立的随机上传令牌。
     */
    private fun decodeIncomingTransferSession(
        sendingPeer: Peer,
        rawFileMetadata: JSONObject,
    ): IncomingTransferSession {

        val sharedFiles = decodeIncomingSharedFiles(rawFileMetadata = rawFileMetadata)
        return IncomingTransferSession(
            sessionId = UUID
                .randomUUID()
                .toString(),
            sendingPeer = sendingPeer,
            sharedFiles = sharedFiles,
            expectedChecksums = decodeExpectedChecksums(rawFileMetadata = rawFileMetadata),
            acceptedFileTokens = sharedFiles.keys.associateWith {

                UUID
                    .randomUUID()
                    .toString()

            },
        )

    }

    /**
     * 校验文件数量、标识、名称和非负长度，保留安全文件名及有界内容类型。
     *
     * @param rawFileMetadata files 对象，以文件 ID 为键；数量、ID 和名称长度受上限约束，声明大小必须非负。
     * @return 保留输入顺序的文件映射，文件名已净化、MIME 类型已截断；格式非法时由外层路由转换错误响应。
     */
    private fun decodeIncomingSharedFiles(
        rawFileMetadata: JSONObject
    ): Map<String, SharedFile> {

        require(rawFileMetadata.length() in 1..MAX_INCOMING_FILES_PER_SESSION) {

            "文件数量必须为 1 至 500"

        }
        val sharedFiles = LinkedHashMap<String, SharedFile>()
        for (sharedFileId in rawFileMetadata.keys()) {

            require(sharedFileId.isNotBlank() && sharedFileId.length <= MAX_INCOMING_FILE_ID_LENGTH) {

                "文件标识无效"

            }
            val fileMetadata = rawFileMetadata.getJSONObject(sharedFileId)
            val fileSize = fileMetadata.getLong("size")
            require(fileSize >= 0) {

                "文件大小无效"

            }
            val fileName = fileMetadata.getString("fileName")
            require(fileName.isNotBlank() && fileName.length <= MAX_INCOMING_FILE_NAME_LENGTH) {

                "文件名无效"

            }
            val mimeType = fileMetadata
                .optString(
                    "fileType",
                    "application/octet-stream",
                )
                .take(n = 200)
            val completeInlineCharacters = resolveCompleteInlineCharacters(
                fileMetadata = fileMetadata,
                fileSize = fileSize,
                mimeType = mimeType,
                isSingleFileRequest = rawFileMetadata.length() == 1,
            )
            val safeSharedFileName = safeFileName(name = fileName)
            sharedFiles[sharedFileId] = SharedFile(
                id = sharedFileId,
                name = if (completeInlineCharacters != null && !safeSharedFileName.endsWith(
                        suffix = ".txt",
                        ignoreCase = true,
                    )) {

                    "${safeSharedFileName.take(n = 216)}.txt"

                } else {

                    safeSharedFileName

                },
                size = fileSize,
                mimeType = if (completeInlineCharacters == null) mimeType else "text/plain",
                text = completeInlineCharacters,
            )

        }
        return sharedFiles

    }

    /**
     * 只把单项文字请求中已证明完整的 preview 作为正文，避免把截断预览保存成完整文件。
     *
     * @param fileMetadata 单个协议文件的元数据，preview 必须是真实字符串而不是 null 或其他 JSON 类型。
     * @param fileSize 协商声明的完整 UTF-8 字节数，必须与预览编码后的字节数一致。
     * @param mimeType 协议内容类型，只有 text 类型允许走内联文字处理。
     * @param isSingleFileRequest 只有单文件请求可直接使用 204 完成，混合批次仍由上传接口发送所有正文。
     * @return 不超过 16 KiB 且长度完全匹配的文字正文；任何证明条件不足时返回 null，保留普通上传流程。
     */
    private fun resolveCompleteInlineCharacters(
        fileMetadata: JSONObject,
        fileSize: Long,
        mimeType: String,
        isSingleFileRequest: Boolean,
    ): String? {

        if (!isSingleFileRequest || !mimeType.startsWith(prefix = "text/", ignoreCase = true) ||
            fileSize > LOCAL_SEND_INLINE_CHARACTERS_MAX_BYTES) {

            return null

        }
        val previewCharacters = fileMetadata.opt("preview") as? String ?: return null
        if (previewCharacters.length > LOCAL_SEND_INLINE_CHARACTERS_MAX_BYTES) return null
        val previewByteCount = previewCharacters
            .toByteArray(charset = Charsets.UTF_8)
            .size
        return previewCharacters.takeIf {

            previewByteCount.toLong() == fileSize

        }

    }

    /**
     * 解码可选 SHA-256，拒绝规范化后不是 64 位十六进制的校验值。
     *
     * @param rawFileMetadata 协商 files 对象；每项 sha256 可省略或为 null，提供时须能规范化为 64 位十六进制。
     * @return 仅包含实际提供有效摘要的文件 ID 到 SHA-256 映射，未提供摘要的项不占条目。
     */
    private fun decodeExpectedChecksums(
        rawFileMetadata: JSONObject
    ): Map<String, String> {

        val expectedChecksums = HashMap<String, String>()
        for (sharedFileId in rawFileMetadata.keys()) {

            val fileMetadata = rawFileMetadata.getJSONObject(sharedFileId)
            if (fileMetadata.has("sha256") && !fileMetadata.isNull("sha256")) {

                val expectedChecksum = fileMetadata
                    .getString("sha256")
                    .replace(oldValue = ":", newValue = "")
                    .lowercase()
                require(incomingChecksumPattern.matches(input = expectedChecksum)) {

                    "校验值无效"

                }
                expectedChecksums[sharedFileId] = expectedChecksum

            }

        }
        return expectedChecksums

    }

    // 接收位置占用与审批等待
    /**
     * 在接收策略锁内占用唯一会话，发布待审批请求或直接完成自动接收决定。
     *
     * @param receivingSession 尚未登记的新批次；允许接收且当前无其他批次时占用唯一位置，并发布审批或直接自动接受。
     * @return 无法接收时返回 403 或 409 响应；登记并发出审批决定或请求后返回 null。
     */
    private fun publishReceivingSessionOrReject(
        receivingSession: IncomingTransferSession
    ): LocalSendHttpResponse? =
        synchronized(receivingSessionLock) {

            val appSettings = loadAppSettings()
            if (!isAcceptingIncomingTransfers || !appSettings.isReceiveEnabled) {

                return@synchronized protocolCodec.createErrorResponse(
                    statusCode = 403,
                    errorMessage = "已暂停接收",
                )

            }
            if (receivingSessions.isNotEmpty()) {

                return@synchronized protocolCodec.createErrorResponse(
                    statusCode = 409,
                    errorMessage = "正在处理其他传输",
                )

            }
            receivingSessions[receivingSession.sessionId] = receivingSession
            if (appSettings.shouldSaveAutomatically) {

                receivingSession.approvalDecision.complete(value = true)

            } else {

                transferStateStore.publishIncomingTransferRequest(
                    incomingRequest = IncomingRequest(
                        id = receivingSession.sessionId,
                        peer = receivingSession.sendingPeer,
                        files = receivingSession.sharedFiles.values.toList(),
                    ),
                )

            }
            null

        }

    /**
     * 等待一次审批，拒绝、超时或请求断开都会在 finally 中撤销未接受的会话。
     *
     * @param receivingSession 已登记的待审批批次；读取其一次性审批结果，结束时清除请求，未接受时撤销批次。
     * @return 在审批时限内明确接受时为 true；拒绝或超时为 false，请求协程结束仍会清理未接受会话。
     */
    private suspend fun awaitIncomingTransferApproval(
        receivingSession: IncomingTransferSession
    ): Boolean {

        var isAccepted = false
        return try {

            isAccepted = withTimeoutOrNull(timeMillis = LOCAL_SEND_APPROVAL_TIMEOUT_MILLIS) {

                receivingSession.approvalDecision.await()

            } == true
            isAccepted

        } finally {

            // 失败或取消统一由会话撤销清理，成功时请求保留到登记文件的同一次状态更新。
            if (!isAccepted) cancelReceivingSession(receivingSession = receivingSession)

        }

    }

    // 获批记录与凭据响应
    /**
     * 与撤销共享会话锁，防止审批刚完成就撤销时又新增无法结束的等待记录。
     *
     * @param receivingSession 刚通过审批的接收批次，登记该批次的全部文件。
     * @return 会话仍允许接收且已发布记录时为 true，暂停接收或已撤销为 false。
     */
    private fun registerApprovedTransferRecords(
        receivingSession: IncomingTransferSession,
    ): Boolean = synchronized(receivingSessionLock) {

        val appSettings = loadAppSettings()
        if (!isAcceptingIncomingTransfers || receivingSession.isCancelled.get() || !appSettings.isReceiveEnabled) {

            return@synchronized false

        }
        transferStateStore.addWaitingTransferRecords(
            sessionId = receivingSession.sessionId,
            peer = receivingSession.sendingPeer,
            direction = Direction.Receive,
            sharedFiles = receivingSession.sharedFiles.values,
        )
        true

    }

    /**
     * 获得明确审批后将完整短文本保存为文件，提交并发布完成事件后才向发送方返回 204。
     *
     * @param receivingSession 已获批准并建立文件记录的会话；只有单项且含完整文字时才占用并处理正文。
     * @return 短文本保存成功为 204，保存或取消失败为对应错误响应；普通文件及不完整预览返回 null 以继续上传。
     */
    private suspend fun saveApprovedInlineCharacters(
        receivingSession: IncomingTransferSession,
    ): LocalSendHttpResponse? {

        val sharedFile = receivingSession.sharedFiles.values
            .singleOrNull()
            ?.takeIf { sharedFile ->

                sharedFile.text != null

            }
            ?: return null
        if (!claimIncomingFileUpload(
                receivingSession = receivingSession,
                sharedFileId = sharedFile.id,
            )) {

            return protocolCodec.createErrorResponse(
                statusCode = 403,
                errorMessage = "接收请求已取消",
            )

        }
        return saveClaimedFile(
            receivingSession = receivingSession,
            sharedFileId = sharedFile.id,
            createSuccessResponse = {

                LocalSendHttpResponse(
                    statusCode = 204,
                    body = "",
                )

            },
        ) { transferRecordId ->

            incomingFileWriter.saveInlineCharacters(
                receivingSession = receivingSession,
                sharedFile = sharedFile,
                transferRecordId = transferRecordId,
            )

        }

    }

    /**
     * 统一文件上传和内联文字的提交、完成通知及占用释放。调用方必须已独占该文件。
     *
     * @param receivingSession 已通过审批的接收批次。
     * @param sharedFileId 已占用文件的清单标识。
     * @param createSuccessResponse 仅在提交和发布事件后构造对应的 200 或 204 响应。
     * @param saveContent 以本地记录 ID 将文件内容写入接收目标并返回结果。
     * @return 提交成功的协议响应或按失败原因生成的错误响应。请求协程取消时释放占用并继续传播。
     */
    private suspend fun saveClaimedFile(
        receivingSession: IncomingTransferSession,
        sharedFileId: String,
        createSuccessResponse: () -> LocalSendHttpResponse,
        saveContent: suspend (String) -> Result<TransferRecord, TransferError>,
    ): LocalSendHttpResponse {

        val transferRecordId = "${receivingSession.sessionId}:$sharedFileId"
        var hasFinishedSaving = false
        return try {

            val saveResult = saveContent(transferRecordId)
            hasFinishedSaving = true
            saveResult.fold(
                success = { completedTransferRecord ->

                    transferStateStore.publishReceivedFile(completedTransferRecord = completedTransferRecord)
                    createSuccessResponse()

                },
                failure = { transferError ->

                    createFailedReceivedContentResponse(
                        receivingSession = receivingSession,
                        transferRecordId = transferRecordId,
                        transferError = transferError,
                    )

                },
            )

        } finally {

            if (!hasFinishedSaving) {

                // 协程取消不会产生领域失败，必须显式结束这条记录，不能留在传输中。
                transferStateStore.finishInterruptedReceive(transferRecordId = transferRecordId)

            }
            finishIncomingFileUpload(
                receivingSession = receivingSession,
                sharedFileId = sharedFileId,
            )

        }

    }

    /**
     * 编码本次会话及逐文件令牌，发送方只持有这些临时上传凭据。
     *
     * @param receivingSession 已获批准的批次，使用其会话 ID 和按文件 ID 索引的临时令牌构造响应。
     * @return 状态为 200 的 JSON 响应，包含 sessionId 及 files 令牌映射，不包含文件正文。
     */
    private fun createAcceptedSessionResponse(
        receivingSession: IncomingTransferSession
    ): LocalSendHttpResponse {

        val acceptedFileTokens = JSONObject()
        receivingSession.acceptedFileTokens.forEach { (sharedFileId, uploadToken) ->

            acceptedFileTokens.put(
                sharedFileId,
                uploadToken,
            )

        }
        return protocolCodec.createJsonResponse(
            statusCode = 200,
            responseBody = JSONObject()
                .put(
                    "sessionId",
                    receivingSession.sessionId,
                )
                .put(
                    "files",
                    acceptedFileTokens,
                ),
        )

    }

    // 逐文件授权与并发占用
    /**
     * 校验已批准状态、实际来源 IP 和逐文件令牌，不等待尚未完成的审批。
     *
     * @param receivingSession 上传要归属的已登记会话，必须未取消且审批已经明确接受。
     * @param httpRequest 当前 HTTP 上传请求，用真实连接来源 IP 与会话发送端比对。
     * @param sharedFileId 文件清单中的 ID，用于取得该项专属上传令牌。
     * @param uploadToken 请求携带的令牌，必须与该文件协商值完全相同。
     * @return 审批已完成且接受、来源匹配、令牌匹配并且会话未取消时为 true；任何条件不符为 false。
     */
    private suspend fun isAuthorizedUpload(
        receivingSession: IncomingTransferSession,
        httpRequest: LocalSendHttpRequest,
        sharedFileId: String,
        uploadToken: String,
    ): Boolean {

        if (receivingSession.isCancelled.get() || !receivingSession.approvalDecision.isCompleted ||
            receivingSession.sendingPeer.ip != httpRequest.remoteIpAddress ||
            receivingSession.acceptedFileTokens[sharedFileId] != uploadToken
        ) {

            return false

        }
        return receivingSession.approvalDecision.await()

    }

    /**
     * 将已完成检查和上传占用放到同一锁内，阻止并发或重复请求保存同一个文件。
     *
     * @param receivingSession 当前授权批次，持锁读取取消状态及完成集合。
     * @param sharedFileId 要独占上传的文件 ID，成功时加入 uploadingFileIds。
     * @return 会话未取消、文件未处理完成且未被其他请求占用时为 true；重复或并发请求为 false。
     */
    private fun claimIncomingFileUpload(
        receivingSession: IncomingTransferSession,
        sharedFileId: String,
    ): Boolean = synchronized(receivingSessionLock) {

        !receivingSession.isCancelled.get() &&
            sharedFileId !in receivingSession.completedFileIds &&
            receivingSession.uploadingFileIds.add(sharedFileId)

    }

    /**
     * 标记文件处理已经结束并释放占用，整批处理完毕后释放接收会话位置。
     *
     * @param receivingSession 文件所属批次；所有文件均处理结束时从接收会话注册表移除。
     * @param sharedFileId 刚结束处理的文件 ID，无论成功失败均记入已处理集合并释放上传占用。
     */
    private fun finishIncomingFileUpload(
        receivingSession: IncomingTransferSession,
        sharedFileId: String,
    ) {

        synchronized(receivingSessionLock) {

            receivingSession.completedFileIds.add(sharedFileId)
            receivingSession.uploadingFileIds.remove(sharedFileId)
            if (receivingSession.completedFileIds.size == receivingSession.sharedFiles.size) {

                receivingSessions.remove(
                    receivingSession.sessionId,
                    receivingSession,
                )

            }

        }

    }

    // 失败响应与批次撤销
    /**
     * 将字节写入失败映射到文件状态和 HTTP 状态，仅实际失败发送全局领域错误事件。
     *
     * @param receivingSession 失败正文所属的会话，读取取消标记以区分用户撤销和真正保存失败。
     * @param transferRecordId 已建立的文件记录标识，失败时仅更新匹配项。
     * @param transferError 写入器返回的领域失败；非取消时还会发布独立错误事件，其 cause 决定格式或摘要失败状态码。
     * @return 取消为 403、正文格式失败为 400、摘要不匹配为 422，其他失败为 500 的 JSON 错误响应。
     */
    private fun createFailedReceivedContentResponse(
        receivingSession: IncomingTransferSession,
        transferRecordId: String,
        transferError: TransferError,
    ): LocalSendHttpResponse {

        val isCancelled = receivingSession.isCancelled.get()
        transferStateStore.finishInterruptedReceive(
            transferRecordId = transferRecordId,
            failure = if (isCancelled) null else transferError,
        )
        if (!isCancelled) transferStateStore.reportTransferError(transferError = transferError)
        val statusCode = when {

            isCancelled -> {

                403

            }
            transferError.cause is IncomingBodyFormatException -> {

                400

            }
            transferError.cause is IncomingChecksumMismatchException -> {

                422

            }
            else -> {

                500

            }

        }
        return protocolCodec.createErrorResponse(
            statusCode = statusCode,
            errorMessage = transferError.message,
        )

    }

    /**
     * 撤销审批并移除会话，再逐个关闭活动正文流和取消尚未完成的文件记录。
     *
     * @param receivingSession 需要撤销的批次；拒绝未完成审批、移除会话、关闭活动输入流，并将仍活动的记录标为 Cancelled。
     */
    private fun cancelReceivingSession(
        receivingSession: IncomingTransferSession
    ) {

        synchronized(receivingSessionLock) {

            if (receivingSession.isCancelled.getAndSet(true)) return
            receivingSession.approvalDecision.complete(value = false)
            receivingSessions.remove(
                receivingSession.sessionId,
                receivingSession,
            )

        }
        transferStateStore.clearIncomingTransferRequest(requestId = receivingSession.sessionId)
        transferStateStore.finishActiveSessionTransfers(
            sessionId = receivingSession.sessionId,
            finalStatus = TransferStatus.Cancelled,
        )

        // 关闭输入流可能等待系统 I/O，先释放会话并结束记录，避免阻塞下一批审批。
        receivingSession.activeInputStreams
            .forEach { inputStream ->

                catchingResult(
                    mapError = { error ->

                        TransferError(
                            message = "无法关闭已取消的接收连接",
                            cause = error,
                        )

                    },
                ) {

                    inputStream.close()

                }
                    .onErr { transferError ->

                        transferStateStore.reportTransferError(transferError = transferError)

                    }

            }

    }

}
