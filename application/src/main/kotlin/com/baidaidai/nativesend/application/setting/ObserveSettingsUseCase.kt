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
     * 订阅当前偏好及后续变更。调用方根据生命周期收集，首次发出前应保留尚未读取的状态。
     *
     * ```kotlin
     * val settings = observeSettingsUseCase()
     * ```
     *
     * @return 持久化配置的只读流。存储读取失败时暂用默认配置并重试，读取错误单独上报。
     */
    operator fun invoke() = settingPreferencesRepository.observeSettings()

}
