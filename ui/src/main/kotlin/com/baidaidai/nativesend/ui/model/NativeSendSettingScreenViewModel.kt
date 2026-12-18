package com.baidaidai.nativesend.ui.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.baidaidai.nativesend.application.notification.CanPostReceiveNotificationsUseCase
import com.baidaidai.nativesend.application.runtime.HasNetworkPermissionUseCase
import com.baidaidai.nativesend.application.runtime.ObserveForegroundServiceStateUseCase
import com.baidaidai.nativesend.application.runtime.ObserveRuntimeErrorUseCase
import com.baidaidai.nativesend.application.setting.ObserveSettingsUseCase
import com.baidaidai.nativesend.application.setting.SetForegroundServiceEnabledUseCase
import com.baidaidai.nativesend.application.setting.SyncSettingsUseCase
import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.uistate.SettingScreenActions
import com.baidaidai.nativesend.ui.uistate.SettingScreenDialog
import com.baidaidai.nativesend.ui.uistate.SettingScreenUiEffect
import com.baidaidai.nativesend.ui.uistate.SettingScreenUiState
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class NativeSendSettingScreenViewModel @Inject constructor(
    // 状态观察
    observeSettingsUseCase: ObserveSettingsUseCase,
    observeForegroundServiceStateUseCase: ObserveForegroundServiceStateUseCase,
    observeRuntimeErrorUseCase: ObserveRuntimeErrorUseCase,
    // 偏好与前台服务控制
    private val syncSettingsUseCase: SyncSettingsUseCase,
    private val setForegroundServiceEnabledUseCase: SetForegroundServiceEnabledUseCase,
    // 传输与权限检查
    private val observeTransferStateUseCase: ObserveTransferStateUseCase,
    private val hasNetworkPermissionUseCase: HasNetworkPermissionUseCase,
    private val canPostReceiveNotificationsUseCase: CanPostReceiveNotificationsUseCase,
) : ViewModel(),
    SettingScreenActions {
    // 页面交互状态
    private val mutableSettingScreenUiState = MutableStateFlow(value = SettingScreenUiState())
    val settingScreenUiState = mutableSettingScreenUiState.asStateFlow()

    // 偏好数据与前台服务状态
    val settingScreenPreferences: StateFlow<AppSettings> = observeSettingsUseCase().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 1_000),
        initialValue = AppSettings(),
    )
    val isForegroundServiceRunning: StateFlow<Boolean> = observeForegroundServiceStateUseCase()

    // 独立错误事件
    private val mutableSettingScreenError = MutableSharedFlow<NativeSendError?>(replay = 1)
    val settingScreenError = mutableSettingScreenError.asSharedFlow()

    // 一次性平台事件
    private val uiEffectChannel = Channel<SettingScreenUiEffect>(capacity = Channel.BUFFERED)
    val uiEffects = uiEffectChannel.receiveAsFlow()

    // 初始化与运行时错误监听
    init {
        viewModelScope.launch {
            observeRuntimeErrorUseCase().collect { error ->
                mutableSettingScreenError.emit(value = error)
            }
        }
    }

    // 基础偏好修改
    override fun updateAlias(alias: String) = syncPreferences { it.copy(alias = alias) }

    override fun updatePort(port: Int) {
        if (port !in 1024..65535) {
            showError(
                title = "无法修改端口",
                message = "端口范围为 1024–65535",
            )
            return
        }
        if (observeTransferStateUseCase().value.transfers.any {
                it.status == TransferStatus.Waiting || it.status == TransferStatus.Transferring
            }
        ) {
            showError(
                title = "无法修改端口",
                message = "请等待传输完成后再修改端口",
            )
            return
        }
        syncPreferences { it.copy(port = port) }
    }

    override fun updateReceiveEnabled(enabled: Boolean) = syncPreferences {
        it.copy(
            isReceiveEnabled = enabled,
            isForegroundServiceEnabled = it.isForegroundServiceEnabled && enabled,
        )
    }

    override fun updateAutoSave(enabled: Boolean) = syncPreferences { it.copy(isAutoSaveEnabled = enabled) }

    override fun updateKeepScreenOn(enabled: Boolean) = syncPreferences { it.copy(isKeepScreenOnEnabled = enabled) }

    // 前台服务与接收通知开关
    override fun updateForegroundServiceEnabled(enabled: Boolean) {
        if (enabled) {
            postEffect(effect = SettingScreenUiEffect.EnableForegroundService)
        } else {
            syncForegroundService(isEnabled = false)
        }
    }

    override fun updateReceiveNotificationsEnabled(enabled: Boolean) {
        if (enabled) {
            postEffect(effect = SettingScreenUiEffect.EnableReceiveNotifications)
        } else {
            syncPreferences { it.copy(isReceiveNotificationEnabled = false) }
        }
    }

    // 目录选择与授权回流
    override fun chooseSaveFolder() = postEffect(effect = SettingScreenUiEffect.PickDirectory)

    fun syncSaveDirectory(uri: String) = syncPreferences { it.copy(saveTreeUri = uri) }

    fun enableForegroundServiceAfterPermission() {
        if (!hasNetworkPermissionUseCase()) {
            showError(
                title = "无法开启前台接收服务",
                message = "需要本地网络权限才能开启前台接收服务",
            )
            return
        }
        syncForegroundService(isEnabled = true)
    }

    fun canPostReceiveNotifications(): Result<Boolean, NotificationError> =
        canPostReceiveNotificationsUseCase().onErr { error ->
            viewModelScope.launch {
                mutableSettingScreenError.emit(value = error)
            }
        }

    fun enableReceiveNotificationsAfterPermission() {
        canPostReceiveNotifications().onOk { canPostReceiveNotifications ->
            if (!canPostReceiveNotifications) {
                showError(
                    title = "通知权限未开启",
                    message = "请在系统设置中允许通知；接收完成通知保持关闭",
                )
                return@onOk
            }
            syncPreferences { it.copy(isReceiveNotificationEnabled = true) }
        }
    }

    // 页面弹窗控制
    override fun showDialog(dialog: SettingScreenDialog) {
        mutableSettingScreenUiState.update {
            it.copy(
                isAliasDialogVisible = dialog == SettingScreenDialog.Alias,
                isPortDialogVisible = dialog == SettingScreenDialog.Port,
                isAboutDialogVisible = dialog == SettingScreenDialog.About,
            )
        }
    }

    override fun dismissDialog() {
        mutableSettingScreenUiState.update {
            it.copy(
                isAliasDialogVisible = false,
                isPortDialogVisible = false,
                isAboutDialogVisible = false,
            )
        }
    }

    // 错误反馈
    fun showError(
        title: String,
        message: String,
        cause: Throwable? = null,
    ) {
        reportError(
            error = SettingError(
                title = title,
                message = message,
                cause = cause,
            ),
        )
    }

    fun reportError(error: NativeSendError) {
        viewModelScope.launch {
            mutableSettingScreenError.emit(value = error)
        }
    }

    override fun clearError() {
        viewModelScope.launch {
            mutableSettingScreenError.emit(value = null)
        }
    }

    // 偏好与服务同步
    private fun syncPreferences(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            syncSettingsUseCase(transform = transform).onErr { error ->
                mutableSettingScreenError.emit(value = error)
            }
        }
    }

    private fun syncForegroundService(isEnabled: Boolean) {
        viewModelScope.launch {
            setForegroundServiceEnabledUseCase(isEnabled = isEnabled).onErr { error ->
                mutableSettingScreenError.emit(value = error)
            }
        }
    }

    // 平台事件发送
    private fun postEffect(effect: SettingScreenUiEffect) {
        viewModelScope.launch { uiEffectChannel.send(element = effect) }
    }
}
