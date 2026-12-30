package com.baidaidai.nativesend.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.baidaidai.nativesend.application.file.AddCharactersUseCase
import com.baidaidai.nativesend.application.file.ReadReceivedCharactersUseCase
import com.baidaidai.nativesend.application.file.ResolveSharedUrisUseCase
import com.baidaidai.nativesend.application.runtime.HasNetworkPermissionUseCase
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
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.ui.uistate.HomeScreenActions
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiEffect
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiState
import com.baidaidai.nativesend.ui.uistate.ReceivedCharacters
import com.baidaidai.nativesend.ui.uistate.ReceivedCharactersAction
import com.baidaidai.nativesend.ui.uistate.ReceivedCharactersActionType
import com.baidaidai.nativesend.ui.uistate.resolveIncomingCharactersUri
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 管理中控的内容选择、对端连接与收发动作，数据流、交互标记和错误事件分别对外暴露。
 *
 * @property resolveSharedUrisUseCase 解析系统或外部分享 URI，分别返回可用文件与解析领域错误。
 * @property addCharactersUseCase 校验整段非空白文字并创建 UTF-8 待发送项目。
 * @property refreshPeersUseCase 触发本机重新广播并刷新附近设备。
 * @property registerPeerUseCase 使用用户输入的设备地址完成手动发现与注册。
 * @param observeTransferStateUseCase 提供服务运行、附近设备、接收申请和传输记录的独立状态流。
 * @property sendFilesUseCase 将已选项目发送到确认的目标，返回领域失败供页面错误流报告。
 * @property respondToTransferUseCase 将接收或拒绝决定提交给指定待审批申请。
 * @property abortTransferUseCase 根据文件传输记录定位并中止所属收发会话。
 * @param observeForegroundReceivedFilesUseCase 提供仅在界面可见时保存完成的接收事件，不争抢接收通知队列。
 * @property readReceivedCharactersUseCase 从已完成的接收记录完整读取受大小约束的 UTF-8 正文，失败返回文件领域错误。
 * @property hasNetworkPermissionUseCase 查询当前局域网授权，决定是否先请求系统权限。
 * @property syncUiVisibilityUseCase 同步界面可见生命周期，供运行时决定是否保持接收监听。
 * @property syncNetworkPermissionUseCase 同步最新局域网授权，协调监听服务的启动或停止。
 */
@HiltViewModel
class NativeSendHomeScreenViewModel @Inject constructor(
    // 内容解析与添加
    private val resolveSharedUrisUseCase: ResolveSharedUrisUseCase,
    private val addCharactersUseCase: AddCharactersUseCase,
    // 设备发现与连接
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
    private val hasNetworkPermissionUseCase: HasNetworkPermissionUseCase,
    private val syncUiVisibilityUseCase: SyncUiVisibilityUseCase,
    private val syncNetworkPermissionUseCase: SyncNetworkPermissionUseCase,
) : ViewModel(), HomeScreenActions {

    // 页面交互状态
    private val mutableHomeScreenUiState = MutableStateFlow(
        value = HomeScreenUiState(
            hasLocalNetworkPermission = hasNetworkPermissionUseCase(),
        ),
    )
    val homeScreenUiState = mutableHomeScreenUiState.asStateFlow()

    // 待发送内容
    private val mutableSelectedFiles = MutableStateFlow<List<SharedFile>>(value = emptyList())
    val selectedFiles = mutableSelectedFiles.asStateFlow()

    // 收发状态与发送目标
    val transferState = observeTransferStateUseCase()
    private val mutableSelectedSendPeer = MutableStateFlow<Peer?>(value = null)
    val selectedSendPeer = mutableSelectedSendPeer.asStateFlow()

    // 前台接收完成正文与待展示记录
    private val mutableReceivedCharacters = MutableStateFlow<ReceivedCharacters?>(value = null)
    val receivedCharacters = mutableReceivedCharacters.asStateFlow()
    private val pendingReceivedCharactersRecords = ArrayDeque<TransferRecord>()
    private var isReadingReceivedCharacters = false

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

    // 前台完成事件订阅，不回放后台接收历史
    init {

        viewModelScope.launch {

            observeForegroundReceivedFilesUseCase()
                .collect { receivedFileRecord ->

                    if (receivedFileRecord.mimeType.startsWith(prefix = "text/", ignoreCase = true)) {

                        pendingReceivedCharactersRecords.addLast(element = receivedFileRecord)
                        showNextReceivedCharacters()

                    }

                }

        }

    }

    // 内容选择与准备
    /** 请求根布局打开系统文件选择器，选择结果再交回中控解析。 */
    override fun pickFiles() = publishHomeScreenUiEffect(effect = HomeScreenUiEffect.PickFiles)

    /** 请求根布局打开照片与视频选择器，沿用系统的临时读取授权。 */
    override fun pickMedia() = publishHomeScreenUiEffect(effect = HomeScreenUiEffect.PickMedia)

    /**
     * 解析并合并共享 URI，按来源去重；保留可用文件，并把解析失败发送到独立错误流。
     *
     * @param sharedUris 系统选择器或外部分享提供的 URI 字符串；空列表不处理，重复来源只解析一次，读取失败通过错误流报告。
     */
    fun resolveSharedUris(
        sharedUris: List<String>
    ) {

        if (sharedUris.isEmpty()) return
        viewModelScope.launch {

            resolveSharedUrisUseCase(sharedUris = sharedUris.distinct())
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
    override fun addCharacters(
        characters: String
    ) {

        addCharactersUseCase(characters = characters)
            .onOk { file ->

                mutableSelectedFiles.update {

                    it + file

                }
                mutableHomeScreenUiState.update {

                    it.copy(isTextDialogVisible = false)

                }

            }
            .onErr { error ->

                viewModelScope.launch {

                    mutableHomeScreenError.emit(value = error)

                }

            }

    }

    // 待发送内容与目标选择
    /**
     * 按 sharedFileId 从待发送列表移除一项，保留其他已选内容。
     *
     * @param sharedFileId 待发送项目的稳定标识；未找到时保留现有列表。
     */
    override fun removeSelectedFile(
        sharedFileId: String
    ) {

        mutableSelectedFiles.update {

            it.filterNot { file ->

                file.id == sharedFileId

            }

        }

    }

    /** 清空本次待发送内容，供用户重新选择分享项目。 */
    override fun clearSelectedFiles() {

        mutableSelectedFiles.value = emptyList()

    }

    /**
     * 检查是否已有分享内容，再保存发送目标以显示发送确认弹窗。
     *
     * @param peer 用户点选的附近设备；已有分享内容时保存为确认弹窗的目标，否则发布缺少内容的错误。
     */
    override fun selectSendPeer(
        peer: Peer
    ) {

        if (selectedFiles.value.isEmpty()) {

            showError(
                title = "尚未选择内容",
                message = "请先选择文件、照片或文本",
            )
            return

        }
        mutableSelectedSendPeer.value = peer

    }

    /** 清空本次发送目标，使发送确认弹窗退出。 */
    override fun clearSelectedSendPeer() {

        mutableSelectedSendPeer.value = null

    }

    // 设备发现与连接
    /** 检查本地网络授权并刷新附近设备，短暂展示刷新中的交互状态。 */
    override fun refreshNearbyPeers() {

        if (!hasNetworkPermissionUseCase()) {

            requestLocalNetworkPermission()
            return

        }
        refreshPeersUseCase()
        mutableHomeScreenUiState.update {

            it.copy(isRefreshing = true)

        }
        viewModelScope.launch {

            delay(timeMillis = 1_800)
            mutableHomeScreenUiState.update {

                it.copy(isRefreshing = false)

            }

        }

    }

    /**
     * 使用用户输入的设备地址发起注册，成功发布连接提示，失败发布领域错误。
     *
     * @param peerAddress 用户输入的 IP 或 IP:端口，提交前去除首尾空白；格式与连接失败由注册用例校验并报告。
     */
    override fun connectPeerByAddress(
        peerAddress: String
    ) {

        if (!hasNetworkPermissionUseCase()) {

            requestLocalNetworkPermission()
            return

        }
        dismissDialog()
        viewModelScope.launch {

            registerPeerUseCase(address = peerAddress.trim())
                .onOk {

                    mutableHomeScreenMessage.value = "已连接到设备"

                }
                .onErr { error ->

                    mutableHomeScreenError.emit(value = error)

                }

        }

    }

    // 发送与接收控制
    /**
     * 读取当前已选内容并检查网络授权，关闭发送确认后启动发送用例，失败交给错误流。
     *
     * @param peer 本次接收设备，发送开始时使用当前已选文件的快照。
     * @param pin 接收端要求的 PIN；未启用 PIN 时传 null，页面只允许输入至多 12 位数字。
     */
    override fun sendSelectedFiles(
        peer: Peer,
        pin: String?,
    ) {

        val selectedSharedFiles = selectedFiles.value
        if (selectedSharedFiles.isEmpty()) {

            showError(
                title = "尚未选择内容",
                message = "请先选择文件、照片或文本",
            )
            return

        }
        if (!hasNetworkPermissionUseCase()) {

            requestLocalNetworkPermission()
            return

        }
        clearSelectedSendPeer()
        viewModelScope.launch {

            sendFilesUseCase(
                peer = peer,
                files = selectedSharedFiles,
                pin = pin,
            )
                .onErr { error ->

                    mutableHomeScreenError.emit(value = error)

                }

        }

    }

    /**
     * 按 incomingRequestId 同意或拒绝当前接收申请，将用户选择交给接收用例。
     *
     * @param incomingRequestId 待审批接收申请的标识，用于将选择送回对应会话。
     * @param isAccepted 用户确认接收时传 true；拒绝或关闭接收弹窗时传 false。
     */
    override fun respondToRequest(
        incomingRequestId: String,
        isAccepted: Boolean,
    ) = respondToTransferUseCase(
        requestId = incomingRequestId,
        isAccepted = isAccepted,
    )

    /**
     * 按 transferRecordId 请求中止对应传输，会话资源由传输层释放。
     *
     * @param transferRecordId 要中止的文件传输记录标识，由传输层定位并取消其所属会话。
     */
    override fun cancelTransfer(
        transferRecordId: String
    ) = abortTransferUseCase(transferId = transferRecordId)

    // 前台接收文字与链接
    /**
     * 复制待审批请求中已证明完整的文字，不改变接收决定。
     *
     * @param incomingRequestId 当前待审批请求标识；过期或已响应请求不执行操作。
     * @param sharedFileId 当前请求中包含完整文字的共享项标识，不使用本机文件 URI 或预览片段。
     */
    override fun copyIncomingCharacters(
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
    override fun copyReceivedCharacters(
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
    override fun openReceivedUri(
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
    override fun clearReceivedCharacters(
        transferRecordId: String,
    ) {

        if (mutableReceivedCharacters.value?.transferRecordId != transferRecordId) return
        mutableReceivedCharacters.value = null
        showNextReceivedCharacters()

    }

    /** 按记录队列逐个读取完整正文，避免多条文本互相覆盖或同时加载所有文本文件。 */
    private fun showNextReceivedCharacters() {

        if (isReadingReceivedCharacters || mutableReceivedCharacters.value != null) return
        isReadingReceivedCharacters = true
        viewModelScope.launch {

            try {

                while (mutableReceivedCharacters.value == null && pendingReceivedCharactersRecords.isNotEmpty()) {

                    val receivedFileRecord = pendingReceivedCharactersRecords.removeFirst()
                    readReceivedCharactersUseCase(receivedFileRecord = receivedFileRecord)
                        .onOk { characters ->

                            mutableReceivedCharacters.value = ReceivedCharacters(
                                transferRecordId = receivedFileRecord.id,
                                fileName = receivedFileRecord.fileName,
                                peerName = receivedFileRecord.peerName,
                                characters = characters,
                            )

                        }
                        .onErr { fileError ->

                            mutableHomeScreenError.emit(value = fileError)

                        }

                }

            } finally {

                isReadingReceivedCharacters = false

            }

        }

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
    override fun requestLocalNetworkPermission() = publishHomeScreenUiEffect(effect = HomeScreenUiEffect.RequestNetworkPermission)

    /**
     * 同步系统回流的局域网授权结果，同时更新中控交互标记与运行时监听策略。
     *
     * @param isGranted 重新查询系统后得到的实际局域网授权结果，同时写入页面标记并同步监听策略。
     */
    fun syncLocalNetworkPermission(
        isGranted: Boolean
    ) {

        mutableHomeScreenUiState.update {

            it.copy(hasLocalNetworkPermission = isGranted)

        }
        syncNetworkPermissionUseCase(isGranted = isGranted)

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
     * 仅切换当前页面对应的弹窗标记，保持互斥显示。
     *
     * @param dialog 用户请求打开的页面输入弹窗类型；对应标记设为 true，其余输入弹窗标记清空。
     */
    override fun showDialog(
        dialog: HomeScreenDialog
    ) {

        mutableHomeScreenUiState.update {

            it.copy(
                isTextDialogVisible = dialog == HomeScreenDialog.Text,
                isConnectDialogVisible = dialog == HomeScreenDialog.Connect,
            )

        }

    }

    /** 清除当前页面的输入弹窗标记，不影响独立的全局错误确认。 */
    override fun dismissDialog() {

        mutableHomeScreenUiState.update {

            it.copy(
                isTextDialogVisible = false,
                isConnectDialogVisible = false,
            )

        }

    }

    // 错误与提示反馈
    /**
     * 构造符合当前页面职责的领域错误，并交给页面错误流统一发布。
     *
     * @param title 必须由用户确认的错误弹窗标题，应说明当前失败的操作。
     * @param message 展示给用户的失败原因或恢复建议，作为领域错误详情发送。
     */
    fun showError(
        title: String,
        message: String,
    ) {

        reportError(
            error = TransferError(
                message = message,
                title = title,
            ),
        )

    }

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
    override fun clearError() {

        viewModelScope.publishScreenError(
            screenErrorEvents = mutableHomeScreenError,
            screenError = null,
        )

    }

    /** 清空已展示的中控操作提示，避免重新进入组合时重复弹出 Snackbar。 */
    override fun clearMessage() {

        mutableHomeScreenMessage.value = null

    }

    // 平台事件发送
    /**
     * 把中控系统操作发送到缓冲事件队列，由根布局消费一次。
     *
     * @param effect 待根布局执行的一次性文件选择、媒体选择或网络授权请求，进入缓冲队列后由平台集成消费。
     */
    private fun publishHomeScreenUiEffect(
        effect: HomeScreenUiEffect
    ) {

        viewModelScope.launch {

            homeScreenUiEffectChannel.send(element = effect)

        }

    }

}
