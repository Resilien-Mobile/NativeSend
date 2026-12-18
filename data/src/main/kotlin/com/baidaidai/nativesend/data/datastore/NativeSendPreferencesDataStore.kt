package com.baidaidai.nativesend.data.datastore

import android.content.Context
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
import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.flatten
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.nativeSendPreferences by preferencesDataStore("nativesend")

/**
 * 将本机设置映射为领域偏好流，并以单次加锁事务保存完整偏好变换。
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
    // 完整偏好写入互斥
    private val settingsSynchronizationMutex = Mutex()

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
            .catch { error ->

                if (isSettingsReadErrorReported.compareAndSet(false, true)) {

                    settingsReadErrorEvents.trySend(
                        element = SettingError(
                            message = "无法读取设置，已使用默认设置：${error.localizedMessage ?: "请检查存储空间后重试"}",
                            cause = error,
                            title = "设置读取失败",
                        ),
                    )

                }
                emit(value = emptyPreferences()
                    .toAppSettings())

            }

    // 偏好与独立错误事件观察

    /**
     * 观察本机偏好并映射为领域设置；读取或映射失败时回退默认设置并单独发出读取错误。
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
     * 在同一互斥事务中读取当前设置、执行偏好变换并保存成功结果。
     *
     * @param transformSettings 在写入互斥范围内根据最新偏好生成新值或校验错误；返回 Err 不写入，回调不能重新进入本组件的写入方法。
     * @return 完整偏好写入成功时为 Ok；读取、回调或保存失败时返回设置领域错误，不将异常暴露给调用方。
     */
    suspend fun syncSettings(
        transformSettings: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError> =
        catchingResult(
            mapError = { error ->

                SettingError(
                    message = error.localizedMessage ?: "无法保存设置，请重试",
                    cause = error,
                )

            },
        ) {

            settingsSynchronizationMutex.withLock {

                val current = preferencesDataStore.data
                    .first()
                    .toAppSettings()
                transformSettings(current)
                    .andThen { next ->

                        preferencesDataStore.edit { values ->

                            values[deviceAliasKey] = next.alias
                            values[themeModeKey] = next.themeMode.name
                            values[dynamicColorsEnabledKey] = next.isDynamicColorEnabled
                            values[receiveEnabledKey] = next.isReceiveEnabled
                            values[autoSaveEnabledKey] = next.isAutoSaveEnabled
                            values[foregroundServiceEnabledKey] = next.isForegroundServiceEnabled
                            values[hiddenFromRecentsKey] = next.isHiddenFromRecents
                            values[receiveNotificationsEnabledKey] = next.isReceiveNotificationEnabled
                            values[keepScreenOnEnabledKey] = next.isKeepScreenOnEnabled
                            values[listenPortKey] = next.port
                            next.saveTreeUri?.let {

                                values[saveDirectoryUriKey] = it

                            } ?: values.remove(saveDirectoryUriKey)

                        }
                        Ok(value = Unit)

                    }

            }

        }
            .flatten()

    // 持久化键值映射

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

                it in 1024..65535

            } ?: 53317,
    )

}
