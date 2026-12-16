package com.baidaidai.nativesend.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.baidaidai.nativesend.application.file.PrepareSharedFilesUseCase
import com.baidaidai.nativesend.application.file.PrepareTextUseCase
import com.baidaidai.nativesend.application.runtime.HasNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.SyncNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.SyncUiVisibilityUseCase
import com.baidaidai.nativesend.application.setting.ObserveSettingsUseCase
import com.baidaidai.nativesend.application.transfer.AbortTransferUseCase
import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.application.transfer.RefreshPeersUseCase
import com.baidaidai.nativesend.application.transfer.RegisterPeerUseCase
import com.baidaidai.nativesend.application.transfer.RespondToTransferUseCase
import com.baidaidai.nativesend.application.transfer.SendFilesUseCase
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class NativeSendHomeScreenViewModel @Inject constructor(
    observeSettingsUseCase: ObserveSettingsUseCase,
    observeTransferStateUseCase: ObserveTransferStateUseCase,
    private val sendFilesUseCase: SendFilesUseCase,
    private val registerPeerUseCase: RegisterPeerUseCase,
    private val refreshPeersUseCase: RefreshPeersUseCase,
    private val respondToTransferUseCase: RespondToTransferUseCase,
    private val abortTransferUseCase: AbortTransferUseCase,
    private val prepareSharedFilesUseCase: PrepareSharedFilesUseCase,
    private val prepareTextUseCase: PrepareTextUseCase,
    private val syncUiVisibilityUseCase: SyncUiVisibilityUseCase,
    private val syncNetworkPermissionUseCase: SyncNetworkPermissionUseCase,
    private val hasNetworkPermissionUseCase: HasNetworkPermissionUseCase,
) : ViewModel(),
    HomeScreenActions {
    // 页面交互标志
    private val localUiState = MutableStateFlow(
        value = HomeScreenUiState(
            hasNetworkPermission = hasNetworkPermissionUseCase(),
        ),
    )
    val homeScreenUiState = localUiState.asStateFlow()

    // 收发数据与只读偏好
    val transferState = observeTransferStateUseCase()
    val homeScreenPreferences = observeSettingsUseCase().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 1_000),
        initialValue = AppSettings(),
    )
    private val mutableSelectedFiles = MutableStateFlow<List<SharedFile>>(value = emptyList())
    val selectedFiles = mutableSelectedFiles.asStateFlow()
    private val mutableSelectedSendPeer = MutableStateFlow<Peer?>(value = null)
    val selectedSendPeer = mutableSelectedSendPeer.asStateFlow()

    // 独立错误事件与操作反馈
    private val mutableHomeScreenError = MutableSharedFlow<NativeSendError?>()
    val homeScreenError = mutableHomeScreenError.asSharedFlow()
    private val mutableMessage = MutableStateFlow<String?>(value = null)
    val message = mutableMessage.asStateFlow()

    // 一次性平台事件
    private val uiEffectChannel = Channel<HomeScreenUiEffect>(capacity = Channel.BUFFERED)
    val uiEffects = uiEffectChannel.receiveAsFlow()

    override fun pickFiles() = postEffect(effect = HomeScreenUiEffect.PickFiles)

    override fun pickMedia() = postEffect(effect = HomeScreenUiEffect.PickMedia)

    override fun requestNetworkPermission() = postEffect(effect = HomeScreenUiEffect.RequestNetworkPermission)

    private fun postEffect(effect: HomeScreenUiEffect) {
        viewModelScope.launch { uiEffectChannel.send(element = effect) }
    }

    fun syncNetworkPermission(isGranted: Boolean) {
        localUiState.update { it.copy(hasNetworkPermission = isGranted) }
        syncNetworkPermissionUseCase(isGranted = isGranted)
    }

    fun syncUiVisibility(isVisible: Boolean) = syncUiVisibilityUseCase(isVisible = isVisible)

    fun addUris(uris: List<String>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            prepareSharedFilesUseCase(uris = uris.distinct())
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

    override fun addText(text: String) {
        prepareTextUseCase(text = text)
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

    override fun removeFile(id: String) {
        mutableSelectedFiles.update { it.filterNot { file -> file.id == id } }
    }

    override fun clearSelection() {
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

    override fun dismissSendPeer() {
        mutableSelectedSendPeer.value = null
    }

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
        dismissSendPeer()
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

    override fun respondToRequest(
        id: String,
        accept: Boolean,
    ) = respondToTransferUseCase(
        id = id,
        isAccepted = accept,
    )

    override fun cancelTransfer(id: String) = abortTransferUseCase(id = id)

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

    override fun dismissError() {
        viewModelScope.launch {
            mutableHomeScreenError.emit(value = null)
        }
    }

    override fun dismissMessage() {
        mutableMessage.value = null
    }
}
