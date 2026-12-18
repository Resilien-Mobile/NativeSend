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
    private val nativeSendPreferencesDataStore: NativeSendPreferencesDataStore,
) : SettingPreferencesRepository {
    override fun observeSettings() = nativeSendPreferencesDataStore.observeSettings()

    override fun observeErrors() = nativeSendPreferencesDataStore.observeErrors()

    override suspend fun syncSettings(
        transform: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError> =
        nativeSendPreferencesDataStore.syncSettings(transform = transform)
}
