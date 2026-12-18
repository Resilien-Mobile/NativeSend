package com.baidaidai.nativesend.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.baidaidai.nativesend.application.file.AddCharactersUseCase
import com.baidaidai.nativesend.application.file.ResolveSharedUrisUseCase
import com.baidaidai.nativesend.application.runtime.HasNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.SyncNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.SyncUiVisibilityUseCase
import com.baidaidai.nativesend.application.transfer.AbortTransferUseCase
import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.application.transfer.RefreshPeersUseCase
import com.baidaidai.nativesend.application.transfer.RegisterPeerUseCase
import com.baidaidai.nativesend.application.transfer.RespondToTransferUseCase
import com.baidaidai.nativesend.application.transfer.SendFilesUseCase
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.ui.uistate.HomeScreenActions
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiEffect
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiState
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

    // 独立错误事件
    private val mutableHomeScreenError = MutableSharedFlow<NativeSendError?>(replay = 1)
    val homeScreenError = mutableHomeScreenError.asSharedFlow()

    // 操作提示
    private val mutableHomeScreenMessage = MutableStateFlow<String?>(value = null)
    val homeScreenMessage = mutableHomeScreenMessage.asStateFlow()

    // 一次性平台事件
    private val homeScreenUiEffectChannel = Channel<HomeScreenUiEffect>(capacity = Channel.BUFFERED)
    val uiEffects = homeScreenUiEffectChannel.receiveAsFlow()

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
