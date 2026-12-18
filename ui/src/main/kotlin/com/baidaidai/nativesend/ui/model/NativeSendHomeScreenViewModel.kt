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
import com.baidaidai.nativesend.domain.file.error.FileError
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
    private val localUiState = MutableStateFlow(
        value = HomeScreenUiState(
            hasNetworkPermission = hasNetworkPermissionUseCase(),
        ),
    )
    val homeScreenUiState = localUiState.asStateFlow()

    // 待发送内容
    private val mutableSelectedFiles = MutableStateFlow<List<SharedFile>>(value = emptyList())
    val selectedFiles = mutableSelectedFiles.asStateFlow()

    // 收发状态与发送目标
    val transferState = observeTransferStateUseCase()
    private val mutableSelectedSendPeer = MutableStateFlow<Peer?>(value = null)
    val selectedSendPeer = mutableSelectedSendPeer.asStateFlow()

    // 独立错误事件
    private val mutableHomeScreenError = MutableSharedFlow<NativeSendError?>()
    val homeScreenError = mutableHomeScreenError.asSharedFlow()

    // 操作提示
    private val mutableMessage = MutableStateFlow<String?>(value = null)
    val message = mutableMessage.asStateFlow()

    // 一次性平台事件
    private val uiEffectChannel = Channel<HomeScreenUiEffect>(capacity = Channel.BUFFERED)
    val uiEffects = uiEffectChannel.receiveAsFlow()

    // 内容选择与准备
    override fun pickFiles() = postEffect(effect = HomeScreenUiEffect.PickFiles)

    override fun pickMedia() = postEffect(effect = HomeScreenUiEffect.PickMedia)

    fun resolveSharedUris(sharedUris: List<String>) {
        if (sharedUris.isEmpty()) return
        viewModelScope.launch {
            resolveSharedUrisUseCase(sharedUris = sharedUris.distinct())
                .onOk { selection ->
                    selection.errors.firstOrNull()?.let { message ->
                        mutableHomeScreenError.emit(
                            value = FileError(
                                message = message,
                                title = "读取文件失败",
                            ),
                        )
                    }
                    mutableSelectedFiles.update { currentSelectedFiles ->
                        (currentSelectedFiles + selection.files).distinctBy { it.uri ?: it.id }
                    }
                }
                .onErr { error ->
                    mutableHomeScreenError.emit(value = error)
                }
        }
    }

    override fun addCharacters(characters: String) {
        addCharactersUseCase(characters = characters)
            .onOk { file ->
                mutableSelectedFiles.update { it + file }
                localUiState.update { it.copy(isTextDialogVisible = false) }
            }
            .onErr { error ->
                viewModelScope.launch {
                    mutableHomeScreenError.emit(value = error)
                }
            }
    }

    // 待发送内容与目标选择
    override fun removeSelectedFile(id: String) {
        mutableSelectedFiles.update { it.filterNot { file -> file.id == id } }
    }

    override fun clearSelectedFiles() {
        mutableSelectedFiles.value = emptyList()
    }

    override fun selectPeer(peer: Peer) {
        if (selectedFiles.value.isEmpty()) {
            showError(
                title = "尚未选择内容",
                message = "请先选择文件、照片或文本",
            )
            return
        }
        mutableSelectedSendPeer.value = peer
    }

    override fun clearSelectedSendPeer() {
        mutableSelectedSendPeer.value = null
    }

    // 设备发现与连接
    override fun refresh() {
        if (!hasNetworkPermissionUseCase()) {
            requestNetworkPermission()
            return
        }
        refreshPeersUseCase()
        localUiState.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            delay(timeMillis = 1_800)
            localUiState.update { it.copy(isRefreshing = false) }
        }
    }

    override fun connect(address: String) {
        if (!hasNetworkPermissionUseCase()) {
            requestNetworkPermission()
            return
        }
        dismissDialog()
        viewModelScope.launch {
            registerPeerUseCase(address = address.trim())
                .onOk { mutableMessage.value = "已连接到设备" }
                .onErr { error ->
                    mutableHomeScreenError.emit(value = error)
                }
        }
    }

    // 发送与接收控制
    override fun send(
        peer: Peer,
        pin: String?,
    ) {
        val files = selectedFiles.value
        if (files.isEmpty()) {
            showError(
                title = "尚未选择内容",
                message = "请先选择文件、照片或文本",
            )
            return
        }
        if (!hasNetworkPermissionUseCase()) {
            requestNetworkPermission()
            return
        }
        clearSelectedSendPeer()
        viewModelScope.launch {
            sendFilesUseCase(
                peer = peer,
                files = files,
                pin = pin,
            ).onErr { error ->
                mutableHomeScreenError.emit(value = error)
            }
        }
    }

    override fun respondToRequest(
        id: String,
        accept: Boolean,
    ) = respondToTransferUseCase(
        id = id,
        isAccepted = accept,
    )

    override fun cancelTransfer(id: String) = abortTransferUseCase(id = id)

    // 权限与生命周期同步
    override fun requestNetworkPermission() = postEffect(effect = HomeScreenUiEffect.RequestNetworkPermission)

    fun syncNetworkPermission(isGranted: Boolean) {
        localUiState.update { it.copy(hasNetworkPermission = isGranted) }
        syncNetworkPermissionUseCase(isGranted = isGranted)
    }

    fun syncUiVisibility(isVisible: Boolean) = syncUiVisibilityUseCase(isVisible = isVisible)

    // 页面弹窗
    override fun showDialog(dialog: HomeScreenDialog) {
        localUiState.update {
            it.copy(
                isTextDialogVisible = dialog == HomeScreenDialog.Text,
                isConnectDialogVisible = dialog == HomeScreenDialog.Connect,
            )
        }
    }

    override fun dismissDialog() {
        localUiState.update {
            it.copy(
                isTextDialogVisible = false,
                isConnectDialogVisible = false,
            )
        }
    }

    // 错误与提示反馈
    fun showError(
        title: String,
        message: String,
    ) {
        viewModelScope.launch {
            mutableHomeScreenError.emit(
                value = TransferError(
                    message = message,
                    title = title,
                ),
            )
        }
    }

    override fun clearError() {
        viewModelScope.launch {
            mutableHomeScreenError.emit(value = null)
        }
    }

    override fun clearMessage() {
        mutableMessage.value = null
    }

    // 平台事件发送
    private fun postEffect(effect: HomeScreenUiEffect) {
        viewModelScope.launch { uiEffectChannel.send(element = effect) }
    }
}
