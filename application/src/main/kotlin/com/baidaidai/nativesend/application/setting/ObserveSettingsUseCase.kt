package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject

class ObserveSettingsUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
) {
    operator fun invoke() = settingPreferencesRepository.observeSettings()
}
