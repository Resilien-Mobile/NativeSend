package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject

class SetForegroundServiceEnabledUseCase @Inject constructor(
    private val repository: SettingPreferencesRepository,
    private val foregroundServiceGateway: ForegroundServiceGateway,
) {
    suspend operator fun invoke(isEnabled: Boolean) {
        require(!isEnabled || foregroundServiceGateway.hasNetworkPermission()) { "需要本地网络权限才能开启前台接收服务" }
        repository.syncSettings {
            it.copy(
                isForegroundServiceEnabled = isEnabled,
                isReceiveEnabled = isEnabled || it.isReceiveEnabled,
            )
        }
    }
}
