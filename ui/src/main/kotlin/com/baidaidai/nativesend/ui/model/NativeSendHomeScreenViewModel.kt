package com.baidaidai.nativesend.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.baidaidai.nativesend.application.file.AddCharactersUseCase
import com.baidaidai.nativesend.application.file.ReadReceivedCharactersUseCase
import com.baidaidai.nativesend.application.file.ResolveSharedUrisUseCase
import com.baidaidai.nativesend.application.runtime.RestartTransferCoreUseCase
import com.baidaidai.nativesend.application.runtime.SyncNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.SyncUiVisibilityUseCase
import com.baidaidai.nativesend.application.transfer.AbortTransferUseCase
import com.baidaidai.nativesend.application.transfer.ObserveForegroundReceivedFilesUseCase
import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.application.transfer.RefreshPeersUseCase
import com.baidaidai.nativesend.application.transfer.RegisterPeerUseCase
import com.baidaidai.nativesend.application.transfer.RespondToTransferUseCase
import com.baidaidai.nativesend.application.transfer.SendFilesUseCase
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiEffect
import com.baidaidai.nativesend.ui.uistate.ReceivedCharacters
import com.baidaidai.nativesend.ui.uistate.ReceivedCharactersAction
import com.baidaidai.nativesend.ui.uistate.ReceivedCharactersActionType
import com.baidaidai.nativesend.ui.uistate.TransferSheetState
import com.baidaidai.nativesend.ui.uistate.resolveIncomingCharactersUri
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.time.TimeSource
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 管理中控的内容选择、对端连接与收发动作，数据流、交互标记和错误事件分别对外暴露。
 *
 * @property resolveSharedUrisUseCase 解析系统或外部分享 URI，分别返回可用文件与解析领域错误。
 * @property addCharactersUseCase 校验整段非空白文字并创建 UTF-8 待发送项目。
 * @property restartTransferCoreUseCase 在用户确认后重启收发监听与设备发现。
 * @property refreshPeersUseCase 触发本机重新广播并刷新附近设备。
 * @property registerPeerUseCase 使用用户输入的设备地址完成手动发现与注册。
 * @param observeTransferStateUseCase 提供服务运行、附近设备、接收申请和传输记录的独立状态流。
 * @property sendFilesUseCase 将已选项目发送到确认的目标，返回领域失败供页面错误流报告。
 * @property respondToTransferUseCase 将接收或拒绝决定提交给指定待审批申请。
 * @property abortTransferUseCase 根据文件传输记录定位并中止所属收发会话。
 * @param observeForegroundReceivedFilesUseCase 提供仅在界面可见时保存完成的接收事件，不争抢接收通知队列。
 * @property readReceivedCharactersUseCase 从已完成的接收记录完整读取受大小约束的 UTF-8 正文，失败返回文件领域错误。
 * @property syncUiVisibilityUseCase 同步界面可见生命周期，供运行时决定是否保持接收监听。
 * @property syncNetworkPermissionUseCase 同步最新局域网授权，协调监听服务的启动或停止。
 */
@HiltViewModel
class NativeSendHomeScreenViewModel @Inject constructor(
    // 内容解析与添加
    private val resolveSharedUrisUseCase: ResolveSharedUrisUseCase,
    private val addCharactersUseCase: AddCharactersUseCase,
    // 设备发现与连接
    private val restartTransferCoreUseCase: RestartTransferCoreUseCase,
    private val refreshPeersUseCase: RefreshPeersUseCase,
    private val registerPeerUseCase: RegisterPeerUseCase,
    // 收发控制
    observeTransferStateUseCase: ObserveTransferStateUseCase,
    private val sendFilesUseCase: SendFilesUseCase,
    private val respondToTransferUseCase: RespondToTransferUseCase,
    private val abortTransferUseCase: AbortTransferUseCase,
    // 前台接收完成正文
    observeForegroundReceivedFilesUseCase: ObserveForegroundReceivedFilesUseCase,
    private val readReceivedCharactersUseCase: ReadReceivedCharactersUseCase,
    // 权限与生命周期
    private val syncUiVisibilityUseCase: SyncUiVisibilityUseCase,
    private val syncNetworkPermissionUseCase: SyncNetworkPermissionUseCase,
) : ViewModel() {

    // 设备发现与页面弹窗
    val isCoreRestarting = restartTransferCoreUseCase.isCoreRestarting
    val hasLocalNetworkPermission = syncNetworkPermissionUseCase.hasLocalNetworkPermission
    private val mutableIsRefreshing = MutableStateFlow(value = false)
    val isRefreshing = mutableIsRefreshing.asStateFlow()
    private val mutableActiveDialog = MutableStateFlow<HomeScreenDialog?>(value = null)
    val activeDialog = mutableActiveDialog.asStateFlow()

    // 待发送内容
    private val mutableSelectedFiles = MutableStateFlow<List<SharedFile>>(value = emptyList())
    val selectedFiles = mutableSelectedFiles.asStateFlow()

    // 收发状态与发送目标
    val transferState = observeTransferStateUseCase()
    private val mutableSendSheetState = MutableStateFlow<TransferSheetState?>(value = null)
    val sendSheetState = mutableSendSheetState.asStateFlow()

    // 只跟踪本机在面板上确认的接收批次，后台通知和自动保存不抢占界面。
    private val mutableReceiveSheetState = MutableStateFlow<TransferSheetState?>(value = null)
    val receiveSheetState = mutableReceiveSheetState.asStateFlow()

    // 当前展示的前台接收正文
    private val mutableReceivedCharacters = MutableStateFlow<ReceivedCharacters?>(value = null)
    val receivedCharacters = mutableReceivedCharacters.asStateFlow()

    // 用户主动请求的文本平台操作
    private val receivedCharactersActionChannel = Channel<ReceivedCharactersAction>(capacity = Channel.BUFFERED)
    val receivedCharactersActions = receivedCharactersActionChannel.receiveAsFlow()

    // 独立错误事件
    private val mutableHomeScreenError = MutableSharedFlow<NativeSendError?>(replay = 1)
    val homeScreenError = mutableHomeScreenError.asSharedFlow()

    // 操作提示
    private val mutableHomeScreenMessage = MutableStateFlow<String?>(value = null)
    val homeScreenMessage = mutableHomeScreenMessage.asStateFlow()

    // 一次性平台事件
    private val homeScreenUiEffectChannel = Channel<HomeScreenUiEffect>(capacity = Channel.BUFFERED)
    val uiEffects = homeScreenUiEffectChannel.receiveAsFlow()

    // 接收事件仅缓冲文件记录。用户关闭上一条后才读取下一份正文，避免阻塞系统通知。
    init {

        viewModelScope.launch {

            observeForegroundReceivedFilesUseCase()
                .filter { receivedFile ->

                    receivedFile.mimeType.startsWith(prefix = "text/", ignoreCase = true)

                }
                .buffer(capacity = Channel.UNLIMITED)
                .collect { receivedFile ->

                    readReceivedCharactersUseCase(receivedFileRecord = receivedFile)
                        .onOk { characters ->

                            mutableReceivedCharacters.value = ReceivedCharacters(
                                transferRecordId = receivedFile.id,
                                fileName = receivedFile.fileName,
                                peerName = receivedFile.peerName,
                                characters = characters,
                            )
                            receivedCharacters.first { displayedCharacters -> displayedCharacters == null }

                        }
                        .onErr { fileError ->

                            mutableHomeScreenError.emit(value = fileError)

                        }

                }

        }

    }

    // 内容选择与准备
    /** 请求根布局打开系统文件选择器，选择结果再交回中控解析。 */
    fun pickFiles() = publishHomeScreenUiEffect(effect = HomeScreenUiEffect.PickFiles)

    /** 请求根布局打开照片与视频选择器，沿用系统的临时读取授权。 */
    fun pickMedia() = publishHomeScreenUiEffect(effect = HomeScreenUiEffect.PickMedia)

    /** 仅在用户点击剪贴板入口时请求一次读取，结果加入待发送清单，仍需用户确认发送。 */
    fun readClipboard() = publishHomeScreenUiEffect(effect = HomeScreenUiEffect.ReadClipboard)

    /** 剪贴板为空或不含可分享内容时提示用户，保留已选项目。 */
    fun reportEmptyClipboard() {

        mutableHomeScreenMessage.value = "剪贴板中没有可分享的内容"

    }

    /**
     * 解析并合并共享 URI，按来源去重；保留可用文件，并把解析失败发送到独立错误流。
     *
     * @param sharedUris 系统选择器、剪贴板或外部分享提供的 URI 字符串；空列表不处理，重复来源只解析一次，读取失败通过错误流报告。
     */
    fun resolveSharedUris(
        sharedUris: List<String>
    ) {

        if (sharedUris.isEmpty()) return
        viewModelScope.launch {

            resolveSharedUrisUseCase(sharedUris = sharedUris)
                .onOk { selection ->

                    selection.errors
                        .firstOrNull()
                        ?.let { error ->

                            mutableHomeScreenError.emit(
                                value = error,
                            )

                        }
                    mutableSelectedFiles.update { currentSelectedFiles ->

                        (currentSelectedFiles + selection.files).distinctBy {

                            it.uri ?: it.id

                        }

                    }

                }
                .onErr { error ->

                    mutableHomeScreenError.emit(value = error)

                }

        }

    }

    /**
     * 把整段文字转换为待发送内容，成功后关闭文字输入弹窗。
     *
     * @param characters 整段待分享文字，按 UTF-8 创建文本文件；必须包含非空白字符，原文内容保留。
     */
    fun addCharacters(
        characters: String
    ) {

        addCharactersUseCase(characters = characters)
            .onOk { file ->

                mutableSelectedFiles.update {

                    it + file

                }
                if (activeDialog.value == HomeScreenDialog.Text) dismissDialog()

            }
            .onErr { error ->

                reportError(error = error)

            }

    }

    // 待发送内容与目标选择
    /**
     * 按 sharedFileId 从待发送列表移除一项，保留其他已选内容。
     *
     * @param sharedFileId 待发送项目的稳定标识；未找到时保留现有列表。
     */
    fun removeSelectedFile(
        sharedFileId: String
    ) {

        mutableSelectedFiles.update {

            it.filterNot { file ->

                file.id == sharedFileId

            }

        }

    }

    /** 清空本次待发送内容，供用户重新选择分享项目。 */
    fun clearSelectedFiles() {

        mutableSelectedFiles.value = emptyList()

    }

    /**
     * 打开面板前校验清单，不把空选择交给发送用例。
     *
     * @return 当前非空的分享清单，未选择内容时发布提示并返回 null。
     */
    private fun getSharedFilesForSending(): List<SharedFile>? {

        val sharedFiles = selectedFiles.value
        if (sharedFiles.isNotEmpty()) return sharedFiles

        reportError(
            error = TransferError(
                title = "尚未选择内容",
                message = "请先选择文件、照片或文本",
            ),
        )
        return null

    }

    /**
     * 打开发送面板，保留该次确认的设备和文件快照。
     *
     * @param peer 用户点选的设备，重复点击不会替换已有面板。
     */
    fun selectSendPeer(
        peer: Peer,
    ) {

        val sharedFiles = getSharedFilesForSending() ?: return
        mutableSendSheetState.compareAndSet(
            expect = null,
            update = TransferSheetState(
                direction = Direction.Send,
                peer = peer,
                sharedFiles = sharedFiles,
            ),
        )

    }

    // 收发面板的关闭与取消
    /**
     * 仅关闭发送确认或已完成的面板，忽略前一批动画结束后迟到的关闭请求。
     *
     * @param transferSheet 发出关闭动作的面板快照。
     */
    fun clearTransferSheet(
        transferSheet: TransferSheetState,
    ) {

        if (!transferSheet.canDismiss) return
        removeMatchingSheet(transferSheet = transferSheet)

    }

    /**
     * 仅取消用户眼前正在传输的批次，迟到的取消不会影响新会话。
     *
     * @param transferSheet 用户点击取消传输时的面板快照。
     */
    fun cancelSheetTransfer(
        transferSheet: TransferSheetState,
    ) {

        val sessionId = transferSheet.sessionId ?: return
        if (!transferSheet.isTransferring) return
        if (removeMatchingSheet(transferSheet = transferSheet)) {

            abortTransferUseCase(transferId = sessionId)

        }

    }

    /** 按传输方向核对并移除面板，只有仍与用户操作的快照一致时才返回 true。 */
    private fun removeMatchingSheet(
        transferSheet: TransferSheetState,
    ): Boolean {

        val currentSheet = if (transferSheet.direction == Direction.Receive) {

            mutableReceiveSheetState

        } else {

            mutableSendSheetState

        }
        return currentSheet.compareAndSet(
            expect = transferSheet,
            update = null,
        )

    }

    // 传输核心与设备发现
    /** 只消费当前弹窗的一次确认，等待监听重建完成后反馈结果，待发送清单不受影响。 */
    fun restartTransferCore() {

        if (!mutableActiveDialog.compareAndSet(
                expect = HomeScreenDialog.RestartCore,
                update = null,
            )
        ) return
        if (!ensureLocalNetworkPermission()) return
        viewModelScope.launch {

            restartTransferCoreUseCase()
            if (transferState.value.isRunning) mutableHomeScreenMessage.value = "核心已重启"

        }

    }

    /** 检查本地网络授权并刷新附近设备，短暂展示刷新中的交互状态。 */
    fun refreshNearbyPeers() {

        if (!ensureLocalNetworkPermission()) return
        if (isRefreshing.value) return
        mutableIsRefreshing.value = true
        refreshPeersUseCase()
        viewModelScope.launch {

            delay(timeMillis = 1_800)
            mutableIsRefreshing.value = false

        }

    }

    /**
     * 使用用户输入的设备地址发起注册，成功发布连接提示，失败发布领域错误。
     *
     * @param peerAddress 用户输入的 IP 或 IP:端口，提交前去除首尾空白；格式与连接失败由注册用例校验并报告。
     */
    fun connectPeerByAddress(
        peerAddress: String
    ) {

        if (!ensureLocalNetworkPermission()) return
        dismissDialog()
        viewModelScope.launch {

            registerPeerUseCase(address = peerAddress)
                .onOk {

                    mutableHomeScreenMessage.value = "已连接到设备"

                }
                .onErr { error ->

                    mutableHomeScreenError.emit(value = error)

                }

        }

    }

    // 发送与接收控制
    /** 提交确认过的清单。仅整批成功才开始计时，拒绝和错误交给独立错误流。 */
    fun sendSelectedFiles() {

        // 在启动协程前锁定当次确认，避免连续点击提交两次。
        val confirmation = mutableSendSheetState.value ?: return
        if (confirmation.isTransferring || confirmation.completedAt != null) return
        if (!ensureLocalNetworkPermission()) return
        val pendingSend = confirmation.copy(isTransferring = true)
        if (!mutableSendSheetState.compareAndSet(expect = confirmation, update = pendingSend)) return

        viewModelScope.launch {

            // 回调在 IO 线程登记批次，后续只接受该批次的进度和最终结果。
            var sendingSheet = pendingSend
            try {

                sendFilesUseCase(
                    peer = confirmation.peer,
                    files = confirmation.sharedFiles,
                    pin = null,
                    onSessionStarted = { sessionId ->

                        sendingSheet = pendingSend.copy(sessionId = sessionId)
                        mutableSendSheetState.compareAndSet(
                            expect = pendingSend,
                            update = sendingSheet,
                        )

                    },
                )
                    .onOk {

                        mutableSendSheetState.compareAndSet(
                            expect = sendingSheet,
                            update = confirmation.copy(completedAt = TimeSource.Monotonic.markNow()),
                        )

                    }
                    .onErr { error ->

                        if (mutableSendSheetState.value == sendingSheet) {

                            mutableHomeScreenError.emit(value = error)

                        }

                    }

            } finally {

                // 探测期间切网可能直接取消协程，只移除仍属于本次发送的加载面板。
                mutableSendSheetState.compareAndSet(
                    expect = sendingSheet,
                    update = null,
                )

            }

        }

    }

    // 接收审批与批次结果
    /**
     * 仅响应仍在等待本机选择的申请。只有在面板上接受的批次才继续展示接收进度。
     *
     * @param incomingRequestId 当前面板绑定的本地申请标识，忽略超时或已替换的请求。
     * @param isAccepted 点击接收时为 true，点击拒绝时为 false。
     */
    fun respondToRequest(
        incomingRequestId: String,
        isAccepted: Boolean,
    ) {

        val request = transferState.value.incoming ?: return
        if (request.id != incomingRequestId || mutableReceiveSheetState.value?.sessionId == request.id) return

        // 新请求优先于上一批的完成提示。拒绝时不保留面板，也不产生接收记录。
        val receivingSheet = if (isAccepted) {

            TransferSheetState(
                incomingRequest = request,
                isTransferring = true,
            )

        } else {

            null

        }
        mutableReceiveSheetState.value = receivingSheet
        respondToTransferUseCase(
            requestId = request.id,
            isAccepted = isAccepted,
        )
        if (receivingSheet != null) observeReceiveCompletion(receivingSheet = receivingSheet)

    }

    /**
     * 只等待一次批次终态，字节进度直接由界面观察记录。取消、失败和未能登记的请求不显示对勾。
     *
     * @param receivingSheet 确认时固定的清单和会话，迟到的结果不能覆盖新请求。
     */
    private fun observeReceiveCompletion(
        receivingSheet: TransferSheetState,
    ) {

        val sessionId = receivingSheet.sessionId ?: return
        viewModelScope.launch {

            // 接收端在同一次状态更新中撤下审批并登记文件，不能将等待首个字节当作完成。
            val finalState = transferState.first { snapshot ->

                snapshot.incoming?.id != sessionId && snapshot.transfers.none { record ->

                    record.sessionId == sessionId && record.status.isTransferActive()

                }

            }
            val completedFileCount = finalState.transfers.count { record ->

                record.sessionId == sessionId && record.direction == Direction.Receive &&
                    record.status == TransferStatus.Completed

            }
            val completedSheet = if (completedFileCount == receivingSheet.sharedFiles.size) {

                receivingSheet.copy(
                    isTransferring = false,
                    completedAt = TimeSource.Monotonic.markNow(),
                )

            } else {

                null

            }
            mutableReceiveSheetState.compareAndSet(
                expect = receivingSheet,
                update = completedSheet,
            )

        }

    }

    /**
     * 按 transferRecordId 请求中止对应传输，会话资源由传输层释放。
     *
     * @param transferRecordId 要中止的文件传输记录标识，由传输层定位并取消其所属会话。
     */
    fun cancelTransfer(
        transferRecordId: String
    ) = abortTransferUseCase(transferId = transferRecordId)

    // 前台接收文字与链接
    /**
     * 复制待审批请求中已证明完整的文字，不改变接收决定。
     *
     * @param incomingRequestId 当前待审批请求标识；过期或已响应请求不执行操作。
     * @param sharedFileId 当前请求中包含完整文字的共享项标识，不使用本机文件 URI 或预览片段。
     */
    fun copyIncomingCharacters(
        incomingRequestId: String,
        sharedFileId: String,
    ) {

        val incomingRequest = transferState.value.incoming
            ?.takeIf { incomingRequest ->

                incomingRequest.id == incomingRequestId

            }
            ?: return
        val characters = incomingRequest.files
            .firstOrNull { sharedFile ->

                sharedFile.id == sharedFileId

            }
            ?.text
            ?: return
        publishReceivedCharactersAction(
            actionType = ReceivedCharactersActionType.Copy,
            characters = characters,
        )

    }

    /**
     * 将当前完成弹窗的完整正文交给根布局复制，保留弹窗以便继续打开或关闭。
     *
     * @param transferRecordId 用户当次操作的已完成接收记录标识；不匹配当前弹窗时忽略。
     */
    fun copyReceivedCharacters(
        transferRecordId: String,
    ) {

        val receivedCharacters = mutableReceivedCharacters.value
            ?.takeIf { receivedCharacters ->

                receivedCharacters.transferRecordId == transferRecordId

            }
            ?: return
        publishReceivedCharactersAction(
            actionType = ReceivedCharactersActionType.Copy,
            characters = receivedCharacters.characters,
        )

    }

    /**
     * 校验当前完成文本确实为单个受支持链接，再请求系统打开，不执行接收审批。
     *
     * @param transferRecordId 已保存且当前展示的接收记录标识；旧弹窗回调不会打开下一条文本。
     */
    fun openReceivedUri(
        transferRecordId: String,
    ) {

        val receivedCharacters = mutableReceivedCharacters.value
            ?.takeIf { receivedCharacters ->

                receivedCharacters.transferRecordId == transferRecordId

            }
            ?: return
        if (resolveIncomingCharactersUri(characters = receivedCharacters.characters) == null) {

            reportError(
                error = FileError(
                    title = "无法打开链接",
                    message = "收到的正文不是支持打开的单个链接",
                ),
            )
            return

        }
        publishReceivedCharactersAction(
            actionType = ReceivedCharactersActionType.OpenUri,
            characters = receivedCharacters.characters,
        )

    }

    /**
     * 关闭当前完成正文，按顺序读取下一条前台收到的文本；保存的文件保持不变。
     *
     * @param transferRecordId 要关闭的当前接收记录标识，过期回调不会清除另一条正文。
     */
    fun clearReceivedCharacters(
        transferRecordId: String,
    ) {

        if (mutableReceivedCharacters.value?.transferRecordId != transferRecordId) return
        // 正文弹窗已告知接收结果，不再展示同一批的完成对勾。
        val completedSheet = mutableReceiveSheetState.value
        if (completedSheet?.sessionId == transferRecordId.substringBefore(delimiter = ':')) {

            clearTransferSheet(transferSheet = completedSheet)

        }
        mutableReceivedCharacters.value = null

    }

    /**
     * 将用户主动触发的完整正文操作发送给根布局，复制和打开均不在 ViewModel 中调用平台 API。
     *
     * @param actionType 用户选择的复制或打开操作。
     * @param characters 已证明完整的原文，不是预览片段或文件保存地址。
     */
    private fun publishReceivedCharactersAction(
        actionType: ReceivedCharactersActionType,
        characters: String,
    ) {

        viewModelScope.launch {

            receivedCharactersActionChannel.send(
                element = ReceivedCharactersAction(
                    actionType = actionType,
                    characters = characters,
                ),
            )

        }

    }

    /**
     * 平台完成复制后发布轻量提示；保留原文和接收决定供后续操作。
     *
     * @param actionType 已经成功执行的用户操作；打开链接交由目标应用展示，仅复制需要应用内提示。
     */
    fun reportReceivedCharactersActionCompleted(
        actionType: ReceivedCharactersActionType,
    ) {

        if (actionType == ReceivedCharactersActionType.Copy) {

            mutableHomeScreenMessage.value = "已复制完整文本"

        }

    }

    // 权限与生命周期同步
    /** 发布一次本地网络授权请求，由根布局选择系统授权弹窗或应用设置入口。 */
    fun requestLocalNetworkPermission() = publishHomeScreenUiEffect(effect = HomeScreenUiEffect.RequestNetworkPermission)

    /**
     * 请求运行时从平台重新读取网络授权。
     *
     * @return 此刻是否已获局域网授权。
     */
    fun syncLocalNetworkPermission(): Boolean = syncNetworkPermissionUseCase()

    /**
     * 在发现、连接或发送前检查授权，未授权时请求系统交互。
     *
     * @return 仅在当前操作可以继续时返回 true。
     */
    private fun ensureLocalNetworkPermission(): Boolean {

        if (syncLocalNetworkPermission()) return true
        requestLocalNetworkPermission()
        return false

    }

    /**
     * 把界面可见性同步给运行时协调器，用于决定接收监听器是否持续运行。
     *
     * @param isVisible 页面进入可见生命周期时传 true；非配置变更导致的停止或释放时传 false。
     */
    fun syncUiVisibility(
        isVisible: Boolean
    ) = syncUiVisibilityUseCase(isVisible = isVisible)

    // 页面弹窗
    /**
     * 打开指定弹窗，同时替换当前页面先前的输入弹窗。
     *
     * @param dialog 用户请求的弹窗类型。
     */
    fun showDialog(
        dialog: HomeScreenDialog,
    ) {

        mutableActiveDialog.value = dialog

    }

    /** 关闭当前页面的弹窗，保留独立的全局错误确认。 */
    fun dismissDialog() {

        mutableActiveDialog.value = null

    }

    // 错误与提示反馈
    /**
     * 将原始领域错误发布到页面独立 SharedFlow，供根布局显示必须确认的提示。
     *
     * @param error 待展示的领域错误，保留其标题、详情与原因并发布到当前页面的独立错误流。
     */
    fun reportError(
        error: NativeSendError
    ) {

        viewModelScope.publishScreenError(
            screenErrorEvents = mutableHomeScreenError,
            screenError = error,
        )

    }

    /** 在用户确认后向页面错误流发送 null，清除根布局持有的错误。 */
    fun clearError() {

        viewModelScope.publishScreenError(
            screenErrorEvents = mutableHomeScreenError,
            screenError = null,
        )

    }

    /** 清空已展示的中控操作提示，避免重新进入组合时重复弹出 Snackbar。 */
    fun clearMessage() {

        mutableHomeScreenMessage.value = null

    }

    // 平台事件发送
    /**
     * 把中控系统操作发送到缓冲事件队列，由根布局消费一次。
     *
     * @param effect 待根布局执行的内容选择、剪贴板读取或网络授权请求，进入缓冲队列后由平台集成消费。
     */
    private fun publishHomeScreenUiEffect(
        effect: HomeScreenUiEffect
    ) {

        viewModelScope.launch {

            homeScreenUiEffectChannel.send(element = effect)

        }

    }

}
