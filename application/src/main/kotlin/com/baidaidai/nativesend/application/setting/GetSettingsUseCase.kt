package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/**
 * 读取偏好流的当前首个配置快照。
 *
 * @property settingPreferencesRepository 提供持久化偏好及读取失败回退配置的设置仓储。
 */
class GetSettingsUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
) {

    /**
     * 读取偏好流的当前首个配置快照。
     *
     * @return 等待偏好流首次发出的配置快照；读取失败说明由仓储的独立错误事件流提供。
     */
    suspend operator fun invoke() = settingPreferencesRepository
        .observeSettings()
        .first()

}
