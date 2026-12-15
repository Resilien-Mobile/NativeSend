package com.baidaidai.nativesend.data.setting.repository

import com.baidaidai.nativesend.data.datastore.NativeSendPreferencesDataStore
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingPreferencesRepositoryImpl @Inject constructor(
    private val preferencesDataStore: NativeSendPreferencesDataStore,
) : SettingPreferencesRepository {
    override fun observeSettings() = preferencesDataStore.observeSettings()

    override suspend fun syncSettings(transform: (AppSettings) -> AppSettings) =
        preferencesDataStore.syncSettings(transform = transform)
}
