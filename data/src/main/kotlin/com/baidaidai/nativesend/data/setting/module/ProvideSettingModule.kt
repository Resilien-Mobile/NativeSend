package com.baidaidai.nativesend.data.setting.module

import com.baidaidai.nativesend.data.setting.repository.SettingPreferencesRepositoryImpl
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 声明设置仓储接口与数据实现之间的 Hilt 绑定。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ProvideSettingModule {

    /**
     * 将设置仓储接口绑定到 DataStore 实现，供应用层通过接口注入。
     *
     * @param settingPreferencesRepositoryImpl 将偏好读取、错误事件和原子变换委托给 DataStore 的仓储实现。
     * @return 供应用层观察偏好并原子同步设置的仓储接口。
     */
    @Binds
    abstract fun provideSettingPreferencesRepository(
        settingPreferencesRepositoryImpl: SettingPreferencesRepositoryImpl,
    ): SettingPreferencesRepository

}
