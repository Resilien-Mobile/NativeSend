package com.baidaidai.nativesend.ui.model

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.baidaidai.nativesend.application.file.PrepareSharedFilesUseCase
import com.baidaidai.nativesend.application.file.PrepareTextUseCase
import com.baidaidai.nativesend.application.notification.CanPostReceiveNotificationsUseCase
import com.baidaidai.nativesend.application.runtime.DismissNativeSendErrorUseCase
import com.baidaidai.nativesend.application.runtime.HasNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.ObserveForegroundServiceStateUseCase
import com.baidaidai.nativesend.application.runtime.ObserveRuntimeErrorUseCase
import com.baidaidai.nativesend.application.runtime.SyncNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.SyncUiVisibilityUseCase
import com.baidaidai.nativesend.application.setting.ObserveSettingsUseCase
import com.baidaidai.nativesend.application.setting.SetForegroundServiceEnabledUseCase
import com.baidaidai.nativesend.application.setting.SyncSettingsUseCase
import com.baidaidai.nativesend.application.transfer.AbortTransferUseCase
import com.baidaidai.nativesend.application.transfer.ClearTransferHistoryUseCase
import com.baidaidai.nativesend.application.transfer.FindReceivedTransferUseCase
import com.baidaidai.nativesend.application.transfer.ObserveTransferHistoryUseCase
import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.application.transfer.RefreshPeersUseCase
import com.baidaidai.nativesend.application.transfer.RegisterPeerUseCase
import com.baidaidai.nativesend.application.transfer.RespondToTransferUseCase
import com.baidaidai.nativesend.application.transfer.SendFilesUseCase
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppTab
import com.baidaidai.nativesend.ui.uistate.AppUiState
import com.baidaidai.nativesend.ui.uistate.UiEffect
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Presentation state and user events; Android I/O is reached only through application use cases. */
@HiltViewModel
class NativeSendViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    observeSettingsUseCase: ObserveSettingsUseCase,
    observeTransferStateUseCase: ObserveTransferStateUseCase,
    observeTransferHistoryUseCase: ObserveTransferHistoryUseCase,
    observeForegroundServiceStateUseCase: ObserveForegroundServiceStateUseCase,
    observeRuntimeErrorUseCase: ObserveRuntimeErrorUseCase,
    private val syncSettingsUseCase: SyncSettingsUseCase,
    private val setForegroundServiceEnabledUseCase: SetForegroundServiceEnabledUseCase,
    private val sendFilesUseCase: SendFilesUseCase,
    private val registerPeerUseCase: RegisterPeerUseCase,
    private val refreshPeersUseCase: RefreshPeersUseCase,
    private val respondToTransferUseCase: RespondToTransferUseCase,
    private val abortTransferUseCase: AbortTransferUseCase,
    private val clearTransferHistoryUseCase: ClearTransferHistoryUseCase,
    private val findReceivedTransferUseCase: FindReceivedTransferUseCase,
    private val prepareSharedFilesUseCase: PrepareSharedFilesUseCase,
    private val prepareTextUseCase: PrepareTextUseCase,
    private val syncUiVisibilityUseCase: SyncUiVisibilityUseCase,
    private val syncNetworkPermissionUseCase: SyncNetworkPermissionUseCase,
    private val hasNetworkPermissionUseCase: HasNetworkPermissionUseCase,
    private val dismissNativeSendErrorUseCase: DismissNativeSendErrorUseCase,
    private val canPostReceiveNotificationsUseCase: CanPostReceiveNotificationsUseCase,
) : ViewModel(),
    AppActions {
    private val local = MutableStateFlow(value = AppUiState(tab = restoreTab()))
    private val effectChannel = Channel<UiEffect>(capacity = Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    private val contentState = combine(
        flow = local,
        flow2 = observeTransferStateUseCase(),
        flow3 = observeSettingsUseCase(),
        flow4 = observeTransferHistoryUseCase(),
    ) { ui, transferState, settings, history ->
        ui.copy(
            transferState = transferState,
            settings = settings,
            history = history,
            message = ui.message ?: transferState.error,
        )
    }
    val state: StateFlow<AppUiState> = combine(
        flow = contentState,
        flow2 = observeForegroundServiceStateUseCase(),
        flow3 = observeRuntimeErrorUseCase(),
    ) { ui, isForegroundRunning, runtimeError ->
        ui.copy(
            isForegroundServiceRunning = isForegroundRunning,
            message = ui.message ?: runtimeError,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 1_000),
        initialValue = local.value,
    )

    private fun restoreTab(): AppTab = runCatching {
        AppTab.valueOf(savedStateHandle.get<String>(key = SELECTED_TAB) ?: AppTab.Send.name)
    }.getOrDefault(defaultValue = AppTab.Send)

    override fun selectTab(tab: AppTab) {
        savedStateHandle[SELECTED_TAB] = tab.name
        local.update { it.copy(tab = tab) }
    }
    override fun pickFiles() = postEffect(effect = UiEffect.PickFiles)
    override fun pickMedia() = postEffect(effect = UiEffect.PickMedia)
    override fun chooseSaveFolder() = postEffect(effect = UiEffect.PickDirectory)
    override fun requestNetworkPermission() = postEffect(effect = UiEffect.RequestNetworkPermission)
    override fun openFile(
        uri: String,
        mimeType: String,
    ) = postEffect(
        effect = UiEffect.OpenFile(
            uri = uri,
            mime = mimeType,
        ),
    )

    private fun postEffect(effect: UiEffect) {
        viewModelScope.launch { effectChannel.send(element = effect) }
    }

    fun setNetworkPermission(granted: Boolean) {
        local.update { it.copy(hasNetworkPermission = granted) }
        syncNetworkPermissionUseCase(isGranted = granted)
    }

    fun setUiVisible(visible: Boolean) = syncUiVisibilityUseCase(isVisible = visible)

    fun enableForegroundServiceAfterPermission() {
        if (!hasNetworkPermissionUseCase()) {
            showMessage(message = "需要本地网络权限才能开启前台接收服务")
            return
        }
        syncForegroundService(isEnabled = true)
    }

    fun canPostReceiveNotifications(): Boolean = canPostReceiveNotificationsUseCase()

    fun enableReceiveNotificationsAfterPermission() {
        if (!canPostReceiveNotifications()) {
            showMessage(message = "请在系统设置中允许通知；接收完成通知保持关闭")
            return
        }
        syncSettings { it.copy(isReceiveNotificationEnabled = true) }
    }

    fun openReceivedTransfer(id: String) {
        selectTab(tab = AppTab.History)
        viewModelScope.launch {
            val record = findReceivedTransferUseCase(id = id)
            val uri = record?.uri
            if (record != null && uri != null) {
                openFile(
                    uri = uri,
                    mimeType = record.mimeType,
                )
            } else {
                showMessage(message = "未找到这条接收记录，请在传输记录中查看文件")
            }
        }
    }

    fun addUris(uris: List<String>) {
        viewModelScope.launch {
            try {
                val selection = prepareSharedFilesUseCase(uris = uris)
                selection.errors.firstOrNull()?.let(block = ::showMessage)
                savedStateHandle[SELECTED_TAB] = AppTab.Send.name
                local.update { ui ->
                    ui.copy(
                        selectedFiles = (ui.selectedFiles + selection.files).distinctBy { it.uri ?: it.id },
                        tab = AppTab.Send,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(message = "无法读取所选文件：${error.localizedMessage}")
            }
        }
    }

    override fun addText(text: String) {
        if (text.isBlank()) return
        val file = prepareTextUseCase(text = text)
        savedStateHandle[SELECTED_TAB] = AppTab.Send.name
        local.update {
            it.copy(
                selectedFiles = it.selectedFiles + file,
                tab = AppTab.Send,
            )
        }
    }

    override fun removeFile(id: String) {
        local.update { it.copy(selectedFiles = it.selectedFiles.filterNot { file -> file.id == id }) }
    }

    override fun clearSelection() {
        local.update { it.copy(selectedFiles = emptyList()) }
    }

    override fun send(
        peer: Peer,
        pin: String?,
    ) {
        val files = state.value.selectedFiles
        if (files.isEmpty()) {
            showMessage(message = "请先选择文件、照片或文本")
            return
        }
        if (!hasNetworkPermissionUseCase()) {
            requestNetworkPermission()
            return
        }
        viewModelScope.launch {
            try {
                sendFilesUseCase(
                    peer = peer,
                    files = files,
                    pin = pin,
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(message = error.localizedMessage ?: "发送失败，请重试")
            }
        }
    }

    override fun refresh() {
        if (!hasNetworkPermissionUseCase()) {
            requestNetworkPermission()
            return
        }
        refreshPeersUseCase()
        local.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            delay(timeMillis = 1_800)
            local.update { it.copy(isRefreshing = false) }
        }
    }

    override fun connect(address: String) {
        if (!hasNetworkPermissionUseCase()) {
            requestNetworkPermission()
            return
        }
        viewModelScope.launch {
            try {
                registerPeerUseCase(address = address.trim())
                showMessage(message = "已连接到设备")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(message = error.localizedMessage ?: "连接失败，请检查地址和端口")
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

    override fun clearHistory() {
        viewModelScope.launch {
            try {
                clearTransferHistoryUseCase()
                showMessage(message = "传输记录已清空，接收的文件仍保留")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(message = "清空记录失败：${error.localizedMessage}")
            }
        }
    }

    private fun syncSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            try {
                syncSettingsUseCase(transform = transform)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(message = "设置保存失败：${error.localizedMessage}")
            }
        }
    }

    private fun syncForegroundService(isEnabled: Boolean) {
        viewModelScope.launch {
            try {
                setForegroundServiceEnabledUseCase(isEnabled = isEnabled)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(message = "前台服务设置失败：${error.localizedMessage}")
            }
        }
    }

    override fun updateAlias(alias: String) = syncSettings { it.copy(alias = alias) }
    override fun updateTheme(mode: ThemeMode) = syncSettings { it.copy(themeMode = mode) }
    override fun updateDynamicColors(enabled: Boolean) = syncSettings { it.copy(isDynamicColorEnabled = enabled) }
    override fun updateReceiveEnabled(enabled: Boolean) = syncSettings {
        it.copy(
            isReceiveEnabled = enabled,
            isForegroundServiceEnabled = it.isForegroundServiceEnabled && enabled,
        )
    }
    override fun updateAutoSave(enabled: Boolean) = syncSettings { it.copy(isAutoSaveEnabled = enabled) }
    override fun updateForegroundServiceEnabled(enabled: Boolean) {
        if (enabled) postEffect(effect = UiEffect.EnableForegroundService) else syncForegroundService(isEnabled = false)
    }
    override fun updateReceiveNotificationsEnabled(enabled: Boolean) {
        if (enabled) {
            postEffect(effect = UiEffect.EnableReceiveNotifications)
        } else {
            syncSettings { it.copy(isReceiveNotificationEnabled = false) }
        }
    }
    override fun updateKeepScreenOn(enabled: Boolean) = syncSettings { it.copy(isKeepScreenOnEnabled = enabled) }
    fun updateSaveDirectory(uri: String) = syncSettings { it.copy(saveTreeUri = uri) }

    override fun updatePort(port: Int) {
        if (port !in 1024..65535) {
            showMessage(message = "端口范围为 1024–65535")
            return
        }
        if (state.value.transferState.transfers.any {
                it.status in setOf(
                    TransferStatus.Waiting,
                    TransferStatus.Transferring,
                )
            }
        ) {
            showMessage(message = "请等待传输完成后再修改端口")
            return
        }
        syncSettings { it.copy(port = port) }
    }

    override fun dismissMessage() {
        local.update { it.copy(message = null) }
        dismissNativeSendErrorUseCase()
    }

    fun showMessage(message: String) {
        local.update { it.copy(message = message) }
    }

    private companion object {
        const val SELECTED_TAB = "selectedTab"
    }
}
