package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

class GetSettingsUseCase @Inject constructor(
    private val repository: SettingPreferencesRepository,
) {
    suspend operator fun invoke() = repository.observeSettings().first()
}
