package com.baidaidai.nativesend.data.setting.repository

import com.baidaidai.nativesend.data.datastore.NativeSendPreferencesDataStore
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.github.michaelbull.result.Result
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingPreferencesRepositoryImpl @Inject constructor(
    private val preferencesDataStore: NativeSendPreferencesDataStore,
) : SettingPreferencesRepository {
    override fun observeSettings() = preferencesDataStore.observeSettings()

    override suspend fun syncSettings(
        transform: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError> =
        preferencesDataStore.syncSettings(transform = transform)
}
