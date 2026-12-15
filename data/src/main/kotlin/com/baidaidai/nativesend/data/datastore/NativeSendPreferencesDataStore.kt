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
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

private val Context.nativeSendPreferences by preferencesDataStore("nativesend")

/** The app keeps settings and a bounded transfer ledger locally; no analytics or cloud. */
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
    private val ledger = stringPreferencesKey("history")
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
    private val history =
        data.map { values ->
            runCatching {
                val array = JSONArray(values[ledger] ?: "[]")
                (0 until array.length()).map { index ->
                    val item = array.getJSONObject(index)
                    TransferRecord(
                        id = item.getString("id"),
                        fileName = item.getString("name"),
                        peerName = item.getString("peer"),
                        direction = Direction.valueOf(item.getString("direction")),
                        totalBytes = item.getLong("total"),
                        transferredBytes = item.optLong("bytes"),
                        status = TransferStatus.valueOf(item.getString("status")),
                        createdAt = item.getLong("created"),
                        uri = item.optString("uri").takeIf { it.isNotBlank() },
                        mimeType =
                        item.optString(
                            "mime",
                            "application/octet-stream",
                        ),
                        error = item.optString("error").takeIf { it.isNotBlank() },
                    )
                }
            }.getOrDefault(emptyList())
        }

    fun observeSettings() = settings

    fun observeTransfers() = history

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

    suspend fun syncTransfers(records: List<TransferRecord>) {
        val array = JSONArray()
        records.sortedByDescending { it.createdAt }.take(300).forEach { item ->
            array.put(
                JSONObject().apply {
                    put(
                        "id",
                        item.id,
                    )
                    put(
                        "name",
                        item.fileName,
                    )
                    put(
                        "peer",
                        item.peerName,
                    )
                    put(
                        "direction",
                        item.direction.name,
                    )
                    put(
                        "total",
                        item.totalBytes,
                    )
                    put(
                        "bytes",
                        item.transferredBytes,
                    )
                    put(
                        "status",
                        item.status.name,
                    )
                    put(
                        "created",
                        item.createdAt,
                    )
                    put(
                        "uri",
                        item.uri ?: "",
                    )
                    put(
                        "mime",
                        item.mimeType,
                    )
                    put(
                        "error",
                        item.error ?: "",
                    )
                },
            )
        }
        store.edit { it[ledger] = array.toString() }
    }
}
