package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject

class SyncSettingsUseCase @Inject constructor(
    private val repository: SettingPreferencesRepository,
) {
    suspend operator fun invoke(transform: (AppSettings) -> AppSettings) =
        repository.syncSettings { current ->
            val next = transform(current)
            require(next.port in 1024..65535) { "端口范围为 1024–65535" }
            next.copy(
                alias =
                next.alias
                    .trim()
                    .take(40)
                    .ifBlank { current.alias },
                isForegroundServiceEnabled = next.isForegroundServiceEnabled && next.isReceiveEnabled,
            )
        }
}
