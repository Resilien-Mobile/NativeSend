package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject

class ObserveSettingsUseCase @Inject constructor(
    private val repository: SettingPreferencesRepository,
) {
    operator fun invoke() = repository.observeSettings()
}
