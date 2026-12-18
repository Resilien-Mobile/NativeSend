package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 同步 Android 服务实际启动或停止结果，驱动接收监听器生命周期。
 *
 * @property transferRuntimeCoordinator 将服务实际运行状态与偏好、权限及界面可见性合并的进程级协调器。
 */
class SyncForegroundServiceStateUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 同步 Android 服务实际启动或停止结果，驱动接收监听器生命周期。
     *
     * @param isRunning Android 服务已经成功进入前台时为 true，服务销毁后为 false；此值不代表用户启用偏好。
     */
    operator fun invoke(
        isRunning: Boolean
    ) =
        transferRuntimeCoordinator.syncForegroundServiceRunningState(isForegroundServiceRunning = isRunning)

}
