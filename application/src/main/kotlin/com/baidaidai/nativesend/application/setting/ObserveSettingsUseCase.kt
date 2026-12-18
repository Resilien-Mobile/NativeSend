package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import javax.inject.Inject

/**
 * 观察持久化偏好的实时变化，供界面直接转换为状态流。
 *
 * @property settingPreferencesRepository 提供已保存配置及后续原子更新结果的设置仓储。
 */
class ObserveSettingsUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
) {

    /**
     * 观察持久化偏好的实时变化，供界面直接转换为状态流。
     *
     * @return 持久化配置流；读取失败通过独立错误事件流上报，不混入偏好对象。
     */
    operator fun invoke() = settingPreferencesRepository.observeSettings()

}
