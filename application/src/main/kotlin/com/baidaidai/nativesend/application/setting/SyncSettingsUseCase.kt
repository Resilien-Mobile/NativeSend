package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import javax.inject.Inject

class SyncSettingsUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
) {
    suspend operator fun invoke(
        transform: (AppSettings) -> AppSettings,
    ): Result<Unit, SettingError> =
        settingPreferencesRepository.syncSettings { current ->
            val next = transform(current)
            if (next.port !in 1024..65535) {
                Err(error = SettingError(message = "端口范围为 1024–65535"))
            } else {
                Ok(
                    value = next.copy(
                        alias = next.alias
                            .trim()
                            .take(n = 40)
                            .ifBlank { current.alias },
                        isForegroundServiceEnabled = next.isForegroundServiceEnabled && next.isReceiveEnabled,
                    ),
                )
            }
        }
}
