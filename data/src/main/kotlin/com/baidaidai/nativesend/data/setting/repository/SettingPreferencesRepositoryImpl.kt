package com.baidaidai.nativesend.data.setting.repository

import com.baidaidai.nativesend.data.datastore.NativeSendPreferencesDataStore
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.github.michaelbull.result.Result
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 将设置仓储契约委托给本机 DataStore，向应用层暴露偏好及读取错误流。
 *
 * @property nativeSendPreferencesDataStore 负责偏好键映射、读取失败回退及原子偏好写入的本机持久化组件。
 */
@Singleton
class SettingPreferencesRepositoryImpl @Inject constructor(
    private val nativeSendPreferencesDataStore: NativeSendPreferencesDataStore,
) : SettingPreferencesRepository {

    // 偏好与读取错误观察

    /**
     * 向应用层暴露 DataStore 提供的设置流，保持持久化实现封装在数据层。
     *
     * @return 已保存偏好及后续更新的流；读取失败会发出默认配置，详细原因通过独立错误事件流提供。
     */
    override fun observeSettings() = nativeSendPreferencesDataStore.observeSettings()

    /**
     * 转发设置读取领域错误，供运行时协调器沿独立错误通道上报。
     *
     * @return 消费设置读取错误队列的事件流；读取恢复之前多处订阅引发的同轮失败只排队一次。
     */
    override fun observeErrors() = nativeSendPreferencesDataStore.observeErrors()

    // 偏好原子同步

    /**
     * 将原子偏好变换交给 DataStore；仅成功的变换会被持久化。
     *
     * @param transformSettings 在 DataStore 事务内根据最新偏好生成有效配置或领域错误；回调不能再次调用仓储写入，也不应产生外部副作用。
     * @return 保存完成时为 Ok；回调返回错误、读取或持久化失败时为设置领域错误，失败的变换不会写入。
     */
    override suspend fun syncSettings(
        transformSettings: (AppSettings) -> Result<AppSettings, SettingError>,
    ): Result<Unit, SettingError> =
        nativeSendPreferencesDataStore.syncSettings(transformSettings = transformSettings)

}
