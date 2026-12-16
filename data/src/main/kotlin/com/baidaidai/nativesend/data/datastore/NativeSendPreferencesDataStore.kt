package com.baidaidai.nativesend.data.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.nativeSendPreferences by preferencesDataStore("nativesend")

/** Keeps app settings locally; no analytics or cloud. */
@Singleton
class NativeSendPreferencesDataStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val store = context.applicationContext.nativeSendPreferences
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
    private val data =
        store.data.catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }

    private val settings =
        data.map { values ->
            AppSettings(
                alias =
                values[alias] ?: android.os.Build.MODEL
                    .ifBlank { "NativeSend" },
                themeMode =
                runCatching {
                    ThemeMode.valueOf(
                        values[theme] ?: "System",
                    )
                }.getOrDefault(ThemeMode.System),
                isDynamicColorEnabled = values[dynamic] ?: false,
                isReceiveEnabled = values[receiving] ?: true,
                isAutoSaveEnabled = values[autoSaveKey] ?: false,
                isForegroundServiceEnabled = values[foregroundServer] ?: false,
                isReceiveNotificationEnabled = values[receiveNotifications] ?: false,
                isKeepScreenOnEnabled = values[screenOn] ?: false,
                saveTreeUri = values[directory],
                port = values[port]?.takeIf { it in 1024..65535 } ?: 53317,
            )
        }

    fun observeSettings() = settings

    suspend fun syncSettings(transform: (AppSettings) -> AppSettings): Unit =
        settingsMutex.withLock {
            val next = transform(settings.first())
            store.edit { values ->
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
            Unit
        }
}
