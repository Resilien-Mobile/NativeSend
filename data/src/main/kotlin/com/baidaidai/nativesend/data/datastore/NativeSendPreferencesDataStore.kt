package com.baidaidai.nativesend.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT
import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import com.baidaidai.nativesend.domain.setting.model.validListenPorts
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import java.io.IOException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow

private val Context.nativeSendPreferences by preferencesDataStore("nativesend")

/**
 * 将本机设置映射为领域偏好流，并以单次 DataStore 事务保存完整偏好变换。
 *
 * @param context 提供 applicationContext 的应用环境，用于取得同一进程共享的 NativeSend Preferences DataStore。
 */
@Singleton
class NativeSendPreferencesDataStore @Inject constructor(
    @ApplicationContext context: Context,
) {

    // 本机持久化入口
    private val preferencesDataStore = context.applicationContext.nativeSendPreferences
    // 持久化偏好字段
    private val deviceAliasKey = stringPreferencesKey("alias")
    private val themeModeKey = stringPreferencesKey("theme")
    private val dynamicColorsEnabledKey = booleanPreferencesKey("dynamic_colors")
    private val receiveEnabledKey = booleanPreferencesKey("receiving")
    private val autoSaveEnabledKey = booleanPreferencesKey("auto_save")
    private val foregroundServiceEnabledKey = booleanPreferencesKey("foreground_server")
    private val hiddenFromRecentsKey = booleanPreferencesKey("hide_from_recents")
    private val receiveNotificationsEnabledKey = booleanPreferencesKey("receive_notifications")
    private val keepScreenOnEnabledKey = booleanPreferencesKey("screen_on")
    private val saveDirectoryUriKey = stringPreferencesKey("directory")
    private val listenPortKey = intPreferencesKey("port")
    private val vpnBypassEnabledKey = booleanPreferencesKey("vpn_bypass")

    // 读取错误事件：恢复成功前，多处订阅只上报一次。
    private val isSettingsReadErrorReported = AtomicBoolean(false)
    private val settingsReadErrorEvents = Channel<SettingError>(capacity = Channel.UNLIMITED)

    // 偏好读取与领域错误回退
    private val storedSettingsFlow =
        preferencesDataStore.data
            .map { values ->

                values.toAppSettings()

            }
            .onEach {

                isSettingsReadErrorReported.set(false)

            }
            .retryWhen { error, attempt ->

                // 仅存储读取故障可以临时回退。协程取消和严重错误由上游正常传播。
                if (error !is IOException) return@retryWhen false

                if (isSettingsReadErrorReported.compareAndSet(false, true)) {

                    settingsReadErrorEvents.trySend(
                        element = SettingError(
                            message = "无法读取设置，已使用默认设置：${error.localizedMessage ?: "请检查存储空间后重试"}",
                            cause = error,
                            title = "设置读取失败",
                        ),
                    )

                }
                if (attempt == 0L) {

                    emit(
                        value = emptyPreferences()
                            .toAppSettings(),
                    )

                }
                // 读取恢复后让现有订阅继续收到真实设置，避免一次失败永久结束服务策略观察。
                val backoffExponent = attempt
                    .coerceAtMost(maximumValue = 5L)
                    .toInt()
                delay(timeMillis = 1_000L shl backoffExponent)
                true

            }

    // 偏好与独立错误事件观察

    /**
     * 观察本机偏好并映射为领域设置；存储读取失败时回退默认设置并单独发出读取错误。
     *
     * @return 映射后的持久化偏好流；读取失败的本轮订阅发出默认配置，错误说明排入独立事件队列。
     */
    fun observeSettings() = storedSettingsFlow

    /**
     * 提供设置读取错误事件流，供运行时协调器转发；读取恢复前重复订阅只上报一次失败。
     *
     * @return 消费未处理读取错误的事件流；成功读取会重置去重标记，后续再次失败可重新排队。
     */
    fun observeErrors(): Flow<SettingError> = settingsReadErrorEvents.receiveAsFlow()

    // 完整偏好原子同步

    /**
     * 使用 DataStore 自身的串行事务，读取与变换都基于事务内的最新快照。
     *
     * @param transformSettings 仅变换当前设置。校验失败时保持事务内容原样，不触发偏好更新。
     * @return 保存成功返回 Ok，校验失败保留原领域错误，存储失败附带底层原因。
     */
    suspend fun syncSettings(
        transformSettings: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError> = catchingResult(
        mapError = { cause ->

            SettingError(
                message = cause.localizedMessage ?: "无法保存设置，请重试",
                cause = cause,
            )

        },
    ) {

        var validationError: SettingError? = null
        preferencesDataStore.edit { preferences ->

            transformSettings(preferences.toAppSettings())
                .onOk { updatedSettings ->

                    preferences.writeSettings(appSettings = updatedSettings)

                }
                .onErr { settingError ->

                    validationError = settingError

                }

        }
        validationError?.let { Err(error = it) } ?: Ok(value = Unit)

    }
        .flatten()

    // 持久化键值映射

    /**
     * 只更新本应用管理的字段，清空目录时同时移除旧授权地址。
     *
     * @receiver 当前 edit 事务持有的可变偏好，不可在事务外保留。
     * @param appSettings 已通过校验的完整设置。
     */
    private fun MutablePreferences.writeSettings(
        appSettings: AppSettings,
    ) {

        this[deviceAliasKey] = appSettings.alias
        this[themeModeKey] = appSettings.themeMode.name
        this[dynamicColorsEnabledKey] = appSettings.isDynamicColorEnabled
        this[receiveEnabledKey] = appSettings.isReceiveEnabled
        this[autoSaveEnabledKey] = appSettings.isAutoSaveEnabled
        this[foregroundServiceEnabledKey] = appSettings.isForegroundServiceEnabled
        this[hiddenFromRecentsKey] = appSettings.isHiddenFromRecents
        this[receiveNotificationsEnabledKey] = appSettings.isReceiveNotificationEnabled
        this[keepScreenOnEnabledKey] = appSettings.isKeepScreenOnEnabled
        this[listenPortKey] = appSettings.port
        this[vpnBypassEnabledKey] = appSettings.isVpnBypassEnabled
        appSettings.saveTreeUri?.let { directoryUri ->

            this[saveDirectoryUriKey] = directoryUri

        } ?: remove(saveDirectoryUriKey)

    }

    /**
     * 将持久化偏好映射为领域设置，为缺失或未知枚举值提供应用默认值。
     *
     * @receiver 从 DataStore 读取的不可变 Preferences 快照；读取失败回退时也可为空偏好集合。
     * @return 完整领域配置，缺失值采用默认偏好；未知主题回退跟随系统，无效端口回退 53317。
     */
    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        alias = this[deviceAliasKey] ?: android.os.Build.MODEL.ifBlank {

            "NativeSend"

        },
        themeMode = ThemeMode.entries.firstOrNull {

            it.name == this[themeModeKey]

        } ?: ThemeMode.System,
        isDynamicColorEnabled = this[dynamicColorsEnabledKey] ?: false,
        isReceiveEnabled = this[receiveEnabledKey] ?: true,
        isAutoSaveEnabled = this[autoSaveEnabledKey] ?: false,
        isForegroundServiceEnabled = this[foregroundServiceEnabledKey] ?: false,
        isHiddenFromRecents = this[hiddenFromRecentsKey] ?: false,
        isReceiveNotificationEnabled = this[receiveNotificationsEnabledKey] ?: false,
        isKeepScreenOnEnabled = this[keepScreenOnEnabledKey] ?: false,
        saveTreeUri = this[saveDirectoryUriKey],
        port = this[listenPortKey]
            ?.takeIf {

                it in validListenPorts

            } ?: DEFAULT_LISTEN_PORT,
        isVpnBypassEnabled = this[vpnBypassEnabledKey] ?: false,
    )

}
