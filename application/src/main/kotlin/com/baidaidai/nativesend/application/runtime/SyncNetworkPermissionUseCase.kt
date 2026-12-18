package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 同步系统本地网络授权结果，触发运行策略重新计算。
 *
 * @property transferRuntimeCoordinator 根据网络授权变化启动或停止接收监听器与前台服务的进程级协调器。
 */
class SyncNetworkPermissionUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 同步系统本地网络授权结果，触发运行策略重新计算。
     *
     * @param isGranted 当前系统要求的本地网络权限是否满足；撤销权限会触发关闭监听器和前台服务。
     */
    operator fun invoke(
        isGranted: Boolean
    ) =
        transferRuntimeCoordinator.syncLocalNetworkPermission(hasLocalNetworkPermission = isGranted)

}
