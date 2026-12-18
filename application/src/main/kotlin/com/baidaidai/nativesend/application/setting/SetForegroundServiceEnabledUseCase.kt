package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import javax.inject.Inject

class SetForegroundServiceEnabledUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
    private val foregroundServiceGateway: ForegroundServiceGateway,
) {
    suspend operator fun invoke(isEnabled: Boolean): Result<Unit, SettingError> {
        if (isEnabled && !foregroundServiceGateway.hasNetworkPermission()) {
            return Err(error = SettingError(message = "需要本地网络权限才能开启前台接收服务"))
        }
        return settingPreferencesRepository.syncSettings {
            Ok(
                value = it.copy(
                    isForegroundServiceEnabled = isEnabled,
                    isReceiveEnabled = isEnabled || it.isReceiveEnabled,
                ),
            )
        }
    }
}
