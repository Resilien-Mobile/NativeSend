package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 启动进程级传输运行策略；协调器会保证重复调用只初始化一次。
 *
 * @property transferRuntimeCoordinator 负责缓存清理、领域错误转发和接收生命周期订阅的进程级协调器。
 */
class InitializeNativeSendUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 在应用进程启动时注册传输、偏好和错误订阅，并安排清理过期共享缓存。
     * 重复调用不会增加订阅。初始化返回后，监听器仍需根据权限、可见性和服务偏好决定是否启动。
     *
     * ```kotlin
     * initializeNativeSendUseCase()
     * ```
     */
    operator fun invoke() = transferRuntimeCoordinator.initializeTransferRuntime()

}
