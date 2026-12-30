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
     * 在服务实际进入前台或销毁时更新运行状态。该状态参与监听策略和后台审批通知的判断，不会改写用户偏好。
     *
     * ```kotlin
     * syncForegroundServiceStateUseCase(isRunning = true)
     * ```
     *
     * @param isRunning 成功注册前台通知后传 true，服务销毁时传 false。
     */
    operator fun invoke(
        isRunning: Boolean
    ) =
        transferRuntimeCoordinator.syncForegroundServiceRunningState(isForegroundServiceRunning = isRunning)

}
