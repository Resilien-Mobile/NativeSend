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

/** Keeps app settings locally; no analytics or cloud. */
@Singleton
class NativeSendPreferencesDataStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val preferencesDataStore = context.applicationContext.nativeSendPreferences
    private val alias = stringPreferencesKey("alias")
    private val theme = stringPreferencesKey("theme")
    private val dynamic = booleanPreferencesKey("dynamic_colors")
    private val receiving = booleanPreferencesKey("receiving")
    private val autoSaveKey = booleanPreferencesKey("auto_save")
    private val foregroundServer = booleanPreferencesKey("foreground_server")
    private val receiveNotifications = booleanPreferencesKey("receive_notifications")
    private val screenOn = booleanPreferencesKey("screen_on")
    private val directory = stringPreferencesKey("directory")
    private val port = intPreferencesKey("port")
    private val settingsMutex = Mutex()

    // 读取错误事件：恢复成功前，多处订阅只上报一次。
    private val isReadErrorReported = AtomicBoolean(false)
    private val readErrorEvents = Channel<SettingError>(capacity = Channel.UNLIMITED)

    private val settings =
        preferencesDataStore.data
            .map { values -> values.toAppSettings() }
            .onEach { isReadErrorReported.set(false) }
            .catch { error ->
                if (isReadErrorReported.compareAndSet(false, true)) {
                    readErrorEvents.trySend(
                        element = SettingError(
                            message = "无法读取设置，已使用默认设置：${error.localizedMessage ?: "请检查存储空间后重试"}",
                            cause = error,
                            title = "设置读取失败",
                        ),
                    )
                }
                emit(value = emptyPreferences().toAppSettings())
            }

    fun observeSettings() = settings

    fun observeErrors(): Flow<SettingError> = readErrorEvents.receiveAsFlow()

    suspend fun syncSettings(
        transform: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError> =
        catchingResult(
            mapError = { error ->
                SettingError(
                    message = error.localizedMessage ?: "无法保存设置，请重试",
                    cause = error,
                )
            },
        ) {
            settingsMutex.withLock {
                val current = preferencesDataStore.data.first().toAppSettings()
                transform(current).andThen { next ->
                    preferencesDataStore.edit { values ->
                        values[alias] = next.alias
                        values[theme] = next.themeMode.name
                        values[dynamic] = next.isDynamicColorEnabled
                        values[receiving] = next.isReceiveEnabled
                        values[autoSaveKey] = next.isAutoSaveEnabled
                        values[foregroundServer] = next.isForegroundServiceEnabled
                        values[receiveNotifications] = next.isReceiveNotificationEnabled
                        values[screenOn] = next.isKeepScreenOnEnabled
                        values[port] = next.port
                        next.saveTreeUri?.let { values[directory] = it } ?: values.remove(directory)
                    }
                    Ok(value = Unit)
                }
            }
        }.flatten()

    private fun Preferences.toAppSettings(): AppSettings = AppSettings(
        alias = this[alias] ?: android.os.Build.MODEL.ifBlank { "NativeSend" },
        themeMode = ThemeMode.entries.firstOrNull { it.name == this[theme] } ?: ThemeMode.System,
        isDynamicColorEnabled = this[dynamic] ?: false,
        isReceiveEnabled = this[receiving] ?: true,
        isAutoSaveEnabled = this[autoSaveKey] ?: false,
        isForegroundServiceEnabled = this[foregroundServer] ?: false,
        isReceiveNotificationEnabled = this[receiveNotifications] ?: false,
        isKeepScreenOnEnabled = this[screenOn] ?: false,
        saveTreeUri = this[directory],
        port = this[port]?.takeIf { it in 1024..65535 } ?: 53317,
    )
}
