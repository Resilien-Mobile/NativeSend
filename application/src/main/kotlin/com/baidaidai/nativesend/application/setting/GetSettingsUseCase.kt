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
     * 等待本次订阅的首个配置，取得快照后结束收集。适合服务恢复时核对用户偏好。
     * 需要持续响应变更时使用 [ObserveSettingsUseCase]。
     *
     * ```kotlin
     * val appSettings = getSettingsUseCase()
     * ```
     *
     * @return 当前偏好快照。存储读取失败时可能取得默认配置，失败原因通过独立错误流上报。
     * @throws kotlinx.coroutines.CancellationException 等待首次配置时调用协程被取消。
     */
    suspend operator fun invoke() = settingPreferencesRepository
        .observeSettings()
        .first()

}
