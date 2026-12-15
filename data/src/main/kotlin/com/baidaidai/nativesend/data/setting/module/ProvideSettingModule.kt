package com.baidaidai.nativesend.data.setting.module

import com.baidaidai.nativesend.data.setting.repository.SettingPreferencesRepositoryImpl
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideSettingModule {
    @Binds
    abstract fun provideSettingPreferencesRepository(
        settingPreferencesRepositoryImpl: SettingPreferencesRepositoryImpl,
    ): SettingPreferencesRepository
}
