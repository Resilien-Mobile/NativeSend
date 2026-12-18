package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 观察 Android 前台接收服务的实际运行状态。
 *
 * @property transferRuntimeCoordinator 持有系统服务实际运行快照的进程级协调器。
 */
class ObserveForegroundServiceStateUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 观察 Android 前台接收服务的实际运行状态。
     *
     * @return 前台服务实际运行状态流；新订阅者立即获得当前值。
     */
    operator fun invoke() = transferRuntimeCoordinator.foregroundServiceRunningState

}
