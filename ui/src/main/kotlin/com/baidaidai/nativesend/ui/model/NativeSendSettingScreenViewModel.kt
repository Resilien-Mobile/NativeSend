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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 观察并同步设置偏好，协调系统授权回流和前台接收开关，独立发布设置与运行时错误。
 *
 * @param observeSettingsUseCase 提供持久化偏好流，用于设置页面 StateFlow 及任务隐藏开关的真实偏好订阅。
 * @param observeForegroundServiceStateUseCase 提供前台接收服务实际运行状态，与启用偏好分开展示。
 * @param observeRuntimeErrorUseCase 提供服务运行时错误，初始化后转发到设置页面的独立错误流。
 * @property syncSettingsUseCase 在最新偏好上执行原子变换、校验并持久化。
 * @property setForegroundServiceEnabledUseCase 协调前台接收开关的偏好保存与服务运行。
 * @property observeTransferStateUseCase 检查是否存在活动传输，防止此时变更监听端口。
 * @property hasNetworkPermissionUseCase 授权回流后重新检查本地网络权限，避免无授权启用服务。
 * @property canPostReceiveNotificationsUseCase 检查应用与接收频道是否允许通知，并返回真实平台失败。
 */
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
    val settingScreenPreferences: StateFlow<AppSettings> = observeSettingsUseCase()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 1_000),
            initialValue = AppSettings(),
        )
    val isForegroundServiceRunning: StateFlow<Boolean> = observeForegroundServiceStateUseCase()

    // 任务可见性直接读取实际偏好，避免页面占位默认值短暂取消已保存的隐藏状态
    val hiddenFromRecentsPreference: Flow<Boolean> = observeSettingsUseCase()
        .map { appSettings ->

            appSettings.isHiddenFromRecents

        }
        .distinctUntilChanged()

    // 独立错误事件
    private val mutableSettingScreenError = MutableSharedFlow<NativeSendError?>(replay = 1)
    val settingScreenError = mutableSettingScreenError.asSharedFlow()

    // 一次性平台事件
    private val settingScreenUiEffectChannel = Channel<SettingScreenUiEffect>(capacity = Channel.BUFFERED)
    val uiEffects = settingScreenUiEffectChannel.receiveAsFlow()

    // 初始化与运行时错误监听
    init {

        viewModelScope.launch {

            observeRuntimeErrorUseCase()
                .collect { error ->

                    mutableSettingScreenError.emit(value = error)

                }

        }

    }

    // 基础偏好修改
    /**
     * 将新的本机显示名称作为偏好变更提交，保存失败沿页面错误流报告。
     *
     * @param alias 期望显示给附近设备的名称；保存用例会去除首尾空白并限制为 40 字符，空白输入保留原名称。
     */
    override fun updateAlias(
        alias: String
    ) =
        syncSettingPreferences { currentPreferences ->

            currentPreferences.copy(alias = alias)

        }

    /**
     * 校验端口范围并阻止活动传输期间的端口切换，通过后同步监听端口偏好。
     *
     * @param port 期望监听端口，必须在 1024–65535 之间；存在等待或传输中的记录时拒绝修改。
     */
    override fun updatePort(
        port: Int
    ) {

        if (port !in 1024..65535) {

            showError(
                title = "无法修改端口",
                message = "端口范围为 1024–65535",
            )
            return

        }
        if (observeTransferStateUseCase()
                .value
                .transfers
                .any {

                    it.status == TransferStatus.Waiting || it.status == TransferStatus.Transferring

                }
        ) {

            showError(
                title = "无法修改端口",
                message = "请等待传输完成后再修改端口",
            )
            return

        }
        syncSettingPreferences {

            it.copy(port = port)

        }

    }

    /**
     * 同步接收开关；停用接收时同时关闭前台接收服务偏好。
     *
     * @param isReceiveEnabled 是否允许接收；传 false 时同时保存关闭前台接收服务的偏好。
     */
    override fun updateReceiveEnabled(
        isReceiveEnabled: Boolean
    ) = syncSettingPreferences {

        it.copy(
            isReceiveEnabled = isReceiveEnabled,
            isForegroundServiceEnabled = it.isForegroundServiceEnabled && isReceiveEnabled,
        )

    }

    /**
     * 同步独立的自动保存开关，前台与后台都遵循这一显式接收策略。
     *
     * @param isAutoSaveEnabled 是否跳过逐次确认直接保存；前台接收服务开关不改变此偏好。
     */
    override fun updateAutoSave(
        isAutoSaveEnabled: Boolean
    ) =
        syncSettingPreferences { currentPreferences ->

            currentPreferences.copy(isAutoSaveEnabled = isAutoSaveEnabled)

        }

    /**
     * 同步界面常亮偏好，实际窗口标记由根布局的平台集成维护。
     *
     * @param isKeepScreenOnEnabled 是否在界面打开时保持屏幕常亮，窗口标记由根布局随后同步。
     */
    override fun updateKeepScreenOn(
        isKeepScreenOnEnabled: Boolean
    ) =
        syncSettingPreferences { currentPreferences ->

            currentPreferences.copy(isKeepScreenOnEnabled = isKeepScreenOnEnabled)

        }

    // 前台服务、最近任务与接收通知开关
    /**
     * 启用时请求必要系统授权，停用时直接同步前台接收服务开关。
     *
     * @param isForegroundServiceEnabled 传 true 时先请求缺少的网络与通知权限，回流确认网络可用后启用，通知拒绝不阻止启动；传 false 时直接停用。
     */
    override fun updateForegroundServiceEnabled(
        isForegroundServiceEnabled: Boolean
    ) {

        if (isForegroundServiceEnabled) {

            publishSettingScreenUiEffect(effect = SettingScreenUiEffect.EnableForegroundService)

        } else {

            syncForegroundServiceEnabled(isEnabled = false)

        }

    }

    /**
     * 原子保存最近任务隐藏偏好，由根布局同步系统任务标记；写入失败沿设置错误流上报。
     *
     * @param isHiddenFromRecents 是否隐藏最近任务卡片；只修改该偏好，不启停接收服务或调整自动保存。
     */
    override fun updateHiddenFromRecents(
        isHiddenFromRecents: Boolean,
    ) =
        syncSettingPreferences { currentPreferences ->

            currentPreferences.copy(isHiddenFromRecents = isHiddenFromRecents)

        }

    /**
     * 启用时发起通知权限检查，停用时直接保存接收完成通知开关。
     *
     * @param isReceiveNotificationEnabled 传 true 时先检查系统与频道通知授权，具备条件后保存；传 false 时直接关闭接收完成通知。
     */
    override fun updateReceiveNotificationsEnabled(
        isReceiveNotificationEnabled: Boolean
    ) {

        if (isReceiveNotificationEnabled) {

            publishSettingScreenUiEffect(effect = SettingScreenUiEffect.EnableReceiveNotifications)

        } else {

            syncSettingPreferences {

                it.copy(isReceiveNotificationEnabled = false)

            }

        }

    }

    // 目录选择与授权回流
    /** 请求系统目录选择器，用于指定收到文件后的保存位置。 */
    override fun chooseReceiveDirectory() = publishSettingScreenUiEffect(effect = SettingScreenUiEffect.PickDirectory)

    /**
     * 保存已取得持久读写授权的目录 URI，授权获取由根布局完成。
     *
     * @param directoryUri 已由系统目录选择器取得持久读写授权的树 URI 字符串，后续接收文件保存到此目录。
     */
    fun syncReceiveDirectory(
        directoryUri: String
    ) = syncSettingPreferences {

        it.copy(saveTreeUri = directoryUri)

    }

    /** 重新确认本地网络权限后启用前台接收，缺少授权时保持关闭并报告原因。 */
    fun enableForegroundServiceAfterPermission() {

        if (!hasNetworkPermissionUseCase()) {

            showError(
                title = "无法开启前台接收服务",
                message = "需要本地网络权限才能开启前台接收服务",
            )
            return

        }
        syncForegroundServiceEnabled(isEnabled = true)

    }

    /**
     * 查询应用与频道通知能力；真实平台失败原样发布，不伪装成用户未授权。
     *
     * @return 查询成功时返回应用与接收频道是否都允许通知；查询失败返回通知领域错误，并在页面作用域异步发布到错误流。
     */
    fun canPostReceiveNotifications(): Result<Boolean, NotificationError> =
        canPostReceiveNotificationsUseCase()
            .onErr { error ->

                viewModelScope.launch {

                    mutableSettingScreenError.emit(value = error)

                }

            }

    /** 仅在应用与接收频道均允许通知时保存启用状态，否则说明缺少的授权。 */
    fun enableReceiveNotificationsAfterPermission() {

        canPostReceiveNotifications()
            .onOk { canPostReceiveNotifications ->

                if (!canPostReceiveNotifications) {

                    showError(
                        title = "通知权限未开启",
                        message = "请在系统设置中允许通知；接收完成通知保持关闭",
                    )
                    return@onOk

                }
                syncSettingPreferences {

                    it.copy(isReceiveNotificationEnabled = true)

                }

            }

    }

    // 页面弹窗控制
    /**
     * 仅切换当前页面对应的弹窗标记，保持互斥显示。
     *
     * @param dialog 用户请求打开的页面输入弹窗类型；对应标记设为 true，其余输入弹窗标记清空。
     */
    override fun showDialog(
        dialog: SettingScreenDialog
    ) {

        mutableSettingScreenUiState.update {

            it.copy(
                isAliasDialogVisible = dialog == SettingScreenDialog.Alias,
                isPortDialogVisible = dialog == SettingScreenDialog.Port,
                isAboutDialogVisible = dialog == SettingScreenDialog.About,
            )

        }

    }

    /** 清除当前页面的输入弹窗标记，不影响独立的全局错误确认。 */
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
    /**
     * 构造符合当前页面职责的领域错误，并交给页面错误流统一发布。
     *
     * @param title 必须由用户确认的错误弹窗标题，应说明当前失败的操作。
     * @param message 展示给用户的失败原因或恢复建议，作为领域错误详情发送。
     * @param cause 可选的平台原始异常，仅附在领域错误上保留原因；未提供时为 null。
     */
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

    /**
     * 将原始领域错误发布到页面独立 SharedFlow，供根布局显示必须确认的提示。
     *
     * @param error 待展示的领域错误，保留其标题、详情与原因并发布到当前页面的独立错误流。
     */
    fun reportError(
        error: NativeSendError
    ) {

        viewModelScope.publishScreenError(
            screenErrorEvents = mutableSettingScreenError,
            screenError = error,
        )

    }

    /** 在用户确认后向页面错误流发送 null，清除根布局持有的错误。 */
    override fun clearError() {

        viewModelScope.publishScreenError(
            screenErrorEvents = mutableSettingScreenError,
            screenError = null,
        )

    }

    // 偏好与服务同步
    /**
     * 在页面协程作用域提交一次原子偏好变换，并将保存错误交给根布局确认。
     *
     * @param transformPreferences 在最新持久化偏好上执行的纯变换，返回期望配置；回调内不执行另一次持久化写入。
     */
    private fun syncSettingPreferences(
        transformPreferences: (AppSettings) -> AppSettings
    ) {

        viewModelScope.launch {

            syncSettingsUseCase(transformSettings = transformPreferences)
                .onErr { error ->

                    mutableSettingScreenError.emit(value = error)

                }

        }

    }

    /**
     * 通过专用用例同步前台服务开关，并发布领域层返回的失败。
     *
     * @param isEnabled 已经过必要权限检查的服务启用值，交专用用例协调偏好与运行时状态。
     */
    private fun syncForegroundServiceEnabled(
        isEnabled: Boolean
    ) {

        viewModelScope.launch {

            setForegroundServiceEnabledUseCase(isEnabled = isEnabled)
                .onErr { error ->

                    mutableSettingScreenError.emit(value = error)

                }

        }

    }

    // 平台事件发送
    /**
     * 把设置系统操作发送到缓冲事件队列，由根布局消费一次。
     *
     * @param effect 待根布局执行的一次性目录选择、前台服务授权或通知授权请求，由平台集成消费。
     */
    private fun publishSettingScreenUiEffect(
        effect: SettingScreenUiEffect
    ) {

        viewModelScope.launch {

            settingScreenUiEffectChannel.send(element = effect)

        }

    }

}
