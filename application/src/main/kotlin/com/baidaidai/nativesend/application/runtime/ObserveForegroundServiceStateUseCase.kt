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
     * 读取系统服务实际启动或停止的回报，供设置界面区分“已选择启用”和“已经运行”。
     *
     * ```kotlin
     * val isForegroundServiceRunning = observeForegroundServiceStateUseCase()
     * ```
     *
     * @return 当前服务运行状态的只读流。新订阅者立即获得最新值，停止收集不会停止服务。
     */
    operator fun invoke() = transferRuntimeCoordinator.foregroundServiceRunningState

}
