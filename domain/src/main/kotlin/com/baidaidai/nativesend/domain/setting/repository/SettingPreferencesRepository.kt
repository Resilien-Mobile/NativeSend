package com.baidaidai.nativesend.domain.setting.repository

import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.github.michaelbull.result.Result
import kotlinx.coroutines.flow.Flow

/** 提供偏好观察、读取错误事件和原子偏好变换的仓储契约。 */
interface SettingPreferencesRepository {

    // 偏好快照与读取错误

    /**
     * 观察已保存的偏好快照，保持界面与运行策略使用同一数据来源。
     *
     * @return 已保存配置及后续更新的流；读取失败的说明通过独立错误流上报。
     */
    fun observeSettings(): Flow<AppSettings>

    /**
     * 观察偏好读取失败事件，与偏好状态流分开交给全局错误通道。
     *
     * @return 偏好读取过程中发生的领域错误事件流，不将错误嵌入配置对象。
     */
    fun observeErrors(): Flow<SettingError>

    // 原子偏好更新

    /**
     * 在同一原子操作中读取配置、执行变换并保存，变换失败时不写入。
     *
     * @param transformSettings 基于原子操作内的最新偏好生成有效新偏好或校验错误；回调不应再次写入仓储或产生外部副作用。
     * @return 原子保存结果；变换返回错误或持久化失败时保留原配置并返回设置领域错误。
     */
    suspend fun syncSettings(
        transformSettings: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError>

}
