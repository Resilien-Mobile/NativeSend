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
     * 保存持续接收偏好。启用时先检查局域网授权并同时允许接收，关闭时保留原接收开关。
     * 自动保存偏好保持不变。服务的实际启停由运行时根据新配置和生命周期协调。
     *
     * ```kotlin
     * val saveResult = setForegroundServiceEnabledUseCase(isEnabled = true)
     * ```
     *
     * @param isEnabled 用户显式选择的前台接收服务开关值。
     * @return 偏好保存后返回 `Ok(Unit)`，启用时缺少权限或持久化失败时返回 [SettingError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend operator fun invoke(
        isEnabled: Boolean
    ): Result<Unit, SettingError> {

        if (isEnabled && !foregroundServiceGateway.hasNetworkPermission()) {

            return Err(
                error = SettingError(
                    title = "无法开启前台接收服务",
                    message = "需要本地网络权限才能开启前台接收服务",
                ),
            )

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
