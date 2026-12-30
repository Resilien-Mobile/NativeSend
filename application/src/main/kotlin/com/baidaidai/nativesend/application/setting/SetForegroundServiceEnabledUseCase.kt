package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 校验本地网络权限并原子保存前台接收偏好，启用时同时允许接收。
 *
 * @property settingPreferencesRepository 原子保存前台服务及接收开关的设置仓储。
 * @property foregroundServiceGateway 启用前用于检查系统本地网络权限的运行环境适配接口。
 */
class SetForegroundServiceEnabledUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
    private val foregroundServiceGateway: ForegroundServiceGateway,
) {

    /**
     * 校验本地网络权限并原子保存前台接收偏好，启用时同时允许接收。
     *
     * @param isEnabled 用户显式选择的前台接收开关；开启会同时允许接收，关闭会保留原有接收开关。
     * @return 偏好保存结果；开启时缺少本地网络权限或持久化失败会返回设置领域错误。
     */
    suspend operator fun invoke(
        isEnabled: Boolean
    ): Result<Unit, SettingError> {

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
