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

    /** 启动进程级传输运行策略；协调器会保证重复调用只初始化一次。 */
    operator fun invoke() = transferRuntimeCoordinator.initializeTransferRuntime()

}
