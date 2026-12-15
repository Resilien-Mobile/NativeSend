package com.baidaidai.nativesend.domain.setting.repository

import com.baidaidai.nativesend.domain.setting.model.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingPreferencesRepository {
    fun observeSettings(): Flow<AppSettings>

    suspend fun syncSettings(transform: (AppSettings) -> AppSettings)
}
