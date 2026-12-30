package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 校验端口范围并原子执行传入的偏好变换；失败时不写入配置。
 *
 * @property settingPreferencesRepository 在原子事务内获取最新配置、执行校验并保存有效结果的设置仓储。
 */
class SyncSettingsUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
) {

    /**
     * 在最新配置上执行偏好变换，再统一校验端口、设备名称和接收服务约束。
     *
     * @param transformSettings 基于原子操作内的最新偏好生成期望配置；回调只负责变换，不再次写入仓储或产生外部副作用。
     * @return 校验和原子保存结果；无效端口不写入配置，持久化失败时返回设置领域错误。
     */
    suspend operator fun invoke(
        transformSettings: (AppSettings) -> AppSettings,
    ): Result<Unit, SettingError> =
        settingPreferencesRepository.syncSettings { currentSettings ->

            val updatedSettings = transformSettings(currentSettings)
            if (updatedSettings.port !in 1024..65535) {

                Err(error = SettingError(message = "端口范围为 1024–65535"))

            } else {

                Ok(
                    value = updatedSettings.copy(
                        alias = updatedSettings.alias
                            .trim()
                            .take(n = 40)
                            .ifBlank {

                                currentSettings.alias

                            },
                        isForegroundServiceEnabled =
                            updatedSettings.isForegroundServiceEnabled && updatedSettings.isReceiveEnabled,
                    ),
                )

            }

        }

}
