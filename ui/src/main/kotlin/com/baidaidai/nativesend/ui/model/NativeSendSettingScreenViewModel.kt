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
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.uistate.SettingScreenActions
import com.baidaidai.nativesend.ui.uistate.SettingScreenDialog
import com.baidaidai.nativesend.ui.uistate.SettingScreenUiEffect
import com.baidaidai.nativesend.ui.uistate.SettingScreenUiState
import com.github.michaelbull.result.onErr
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
    observeSettingsUseCase: ObserveSettingsUseCase,
    observeForegroundServiceStateUseCase: ObserveForegroundServiceStateUseCase,
    observeRuntimeErrorUseCase: ObserveRuntimeErrorUseCase,
    private val syncSettingsUseCase: SyncSettingsUseCase,
    private val setForegroundServiceEnabledUseCase: SetForegroundServiceEnabledUseCase,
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
    private val mutableSettingScreenError = MutableSharedFlow<NativeSendError?>()
    val settingScreenError = mutableSettingScreenError.asSharedFlow()

    // 一次性平台事件
    private val uiEffectChannel = Channel<SettingScreenUiEffect>(capacity = Channel.BUFFERED)
    val uiEffects = uiEffectChannel.receiveAsFlow()

    // 运行时错误转发
    init {
        viewModelScope.launch {
            observeRuntimeErrorUseCase().collect { error ->
                mutableSettingScreenError.emit(value = error)
            }
        }
    }

    // 偏好同步
    override fun updateAlias(alias: String) = syncPreferences { it.copy(alias = alias) }

    override fun updateReceiveEnabled(enabled: Boolean) = syncPreferences {
        it.copy(
            isReceiveEnabled = enabled,
            isForegroundServiceEnabled = it.isForegroundServiceEnabled && enabled,
        )
    }

    override fun updateAutoSave(enabled: Boolean) = syncPreferences { it.copy(isAutoSaveEnabled = enabled) }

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

    override fun updateKeepScreenOn(enabled: Boolean) = syncPreferences { it.copy(isKeepScreenOnEnabled = enabled) }

    override fun chooseSaveFolder() = postEffect(effect = SettingScreenUiEffect.PickDirectory)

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

    // 权限回流与目录选择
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

    fun canPostReceiveNotifications(): Boolean = canPostReceiveNotificationsUseCase()

    fun enableReceiveNotificationsAfterPermission() {
        if (!canPostReceiveNotifications()) {
            showError(
                title = "通知权限未开启",
                message = "请在系统设置中允许通知；接收完成通知保持关闭",
            )
            return
        }
        syncPreferences { it.copy(isReceiveNotificationEnabled = true) }
    }

    private fun postEffect(effect: SettingScreenUiEffect) {
        viewModelScope.launch { uiEffectChannel.send(element = effect) }
    }

    // 设置弹窗与错误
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

    override fun dismissError() {
        viewModelScope.launch {
            mutableSettingScreenError.emit(value = null)
        }
    }

    fun showError(
        title: String,
        message: String,
        cause: Throwable? = null,
    ) {
        viewModelScope.launch {
            mutableSettingScreenError.emit(
                value = SettingError(
                    title = title,
                    message = message,
                    cause = cause,
                ),
            )
        }
    }
}
