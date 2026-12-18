package com.baidaidai.nativesend.domain.setting.repository

import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.github.michaelbull.result.Result
import kotlinx.coroutines.flow.Flow

interface SettingPreferencesRepository {
    fun observeSettings(): Flow<AppSettings>

    fun observeErrors(): Flow<SettingError>

    suspend fun syncSettings(
        transform: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError>
}
