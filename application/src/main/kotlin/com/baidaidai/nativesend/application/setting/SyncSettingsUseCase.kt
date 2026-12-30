package com.baidaidai.nativesend.application.setting

import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.MAX_DEVICE_ALIAS_LENGTH
import com.baidaidai.nativesend.domain.setting.model.validListenPorts
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 在同一次偏好更新中校验传输网络配置、设备名称和接收策略。
 *
 * @property settingPreferencesRepository 提供最新快照并原子保存通过校验的设置。
 * @property transferGateway 仅在监听端口或 VPN 直连偏好变更时读取活动传输，避免重启监听器中断收发。
 */
class SyncSettingsUseCase @Inject constructor(
    private val settingPreferencesRepository: SettingPreferencesRepository,
    private val transferGateway: TransferGateway,
) {

    /**
     * 在最新配置上原子更新偏好。设备名去除首尾空白后限制长度，空白名称沿用旧值。
     * 关闭接收时同步关闭前台服务偏好。显式启用服务请使用 [SetForegroundServiceEnabledUseCase] 检查授权。
     *
     * ```kotlin
     * val saveResult = syncSettingsUseCase { currentSettings ->
     *     currentSettings.copy(port = 53317)
     * }
     * ```
     *
     * @param transformSettings 在仓储事务内执行的纯变换，不得在变换内再次写入仓储。
     * @return 新配置持久化后返回 `Ok(Unit)`。端口越界、传输中修改网络配置或持久化失败均保留原配置并返回 [SettingError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend operator fun invoke(
        transformSettings: (AppSettings) -> AppSettings,
    ): Result<Unit, SettingError> =
        settingPreferencesRepository.syncSettings { currentSettings ->

            val updatedSettings = transformSettings(currentSettings)
            if (updatedSettings.port !in validListenPorts) {

                return@syncSettings Err(
                    error = SettingError(
                        title = "无法修改端口",
                        message = "端口范围为 ${validListenPorts.first}–${validListenPorts.last}",
                    ),
                )

            }

            // 等待审批和收发期间只阻止需要重建监听器的变更。
            if (updatedSettings.transferNetworkSettings != currentSettings.transferNetworkSettings &&
                hasActiveTransfers()
            ) {

                val settingName = if (updatedSettings.port != currentSettings.port) "端口" else "“绕过 VPN”选项"
                return@syncSettings Err(
                    error = SettingError(
                        title = "无法修改$settingName",
                        message = "请等待传输完成后再修改$settingName",
                    ),
                )

            }

            Ok(
                value = updatedSettings.copy(
                    alias = updatedSettings.alias
                        .trim()
                        .take(n = MAX_DEVICE_ALIAS_LENGTH)
                        .ifBlank { currentSettings.alias },
                    isForegroundServiceEnabled =
                        updatedSettings.isForegroundServiceEnabled && updatedSettings.isReceiveEnabled,
                ),
            )

        }

    /** @return 存在尚未生成文件记录的待审批请求，或有文件正在等待或传输时返回 true。 */
    private fun hasActiveTransfers(): Boolean {

        val transferState = transferGateway
            .observeTransferState()
            .value
        return transferState.incoming != null || transferState.transfers.any { transferRecord ->

            transferRecord.status.isTransferActive()

        }

    }

}
