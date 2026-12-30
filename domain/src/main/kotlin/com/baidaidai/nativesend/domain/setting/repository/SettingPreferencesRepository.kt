package com.baidaidai.nativesend.domain.setting.repository

import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.github.michaelbull.result.Result
import kotlinx.coroutines.flow.Flow

/** 提供偏好观察、读取错误事件和原子偏好变换的仓储契约。 */
interface SettingPreferencesRepository {

    // 偏好快照与读取错误

    /**
     * 订阅已保存的设置。存储读取暂时失败时提供默认配置，并通过 [observeErrors] 报告原因。
     * 保持订阅会继续重试读取，取消收集会结束本次观察。
     *
     * ```kotlin
     * val settings = settingPreferencesRepository.observeSettings()
     * ```
     *
     * @return 当前配置及后续更新的只读流。读取期间的默认配置不会回写到存储。
     */
    fun observeSettings(): Flow<AppSettings>

    /**
     * 接收偏好读取错误，交由运行时统一转发。读取恢复前同一轮失败仅报告一次。
     * 保存失败直接由 [syncSettings] 返回。
     *
     * ```kotlin
     * val readErrors = settingPreferencesRepository.observeErrors()
     * ```
     *
     * @return 每个错误仅交给一个收集者的事件流。多个收集者会分摊事件。
     */
    fun observeErrors(): Flow<SettingError>

    // 原子偏好更新

    /**
     * 在同一原子操作内读取最新配置、执行变换并保存结果。并发更新按顺序应用，校验失败时保留原配置。
     *
     * ```kotlin
     * val saveResult = settingPreferencesRepository.syncSettings { currentSettings ->
     *     Ok(value = currentSettings.copy(isForegroundServiceEnabled = false))
     * }
     * ```
     *
     * @param transformSettings 基于最新快照生成配置或校验错误的纯函数，禁止在回调中再次写入仓储。
     * @return 事务提交后返回 `Ok(Unit)`。校验、读取或写入失败返回 [SettingError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend fun syncSettings(
        transformSettings: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError>

}
