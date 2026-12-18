package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.application.runtime.TransferRuntimeCoordinator
import javax.inject.Inject

/**
 * 重新协调接收运行条件，并刷新附近设备发现结果。
 *
 * @property transferRuntimeCoordinator 负责重新计算接收运行策略并调用设备发现刷新的进程级协调器。
 */
class RefreshPeersUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /** 重新协调接收运行条件，并刷新附近设备发现结果。 */
    operator fun invoke() = transferRuntimeCoordinator.refreshNearbyPeers()

}
