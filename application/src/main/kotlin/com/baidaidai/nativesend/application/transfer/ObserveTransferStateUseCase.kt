package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

/**
 * 观察接收监听器、附近设备、待确认请求及单文件进度的实时状态。
 *
 * @property transferGateway 持有接收服务、设备发现和单文件进度快照的传输适配接口。
 */
class ObserveTransferStateUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 供界面和前台服务共享同一份监听状态、附近设备、接收申请与传输进度。
     * 订阅和停止收集都不会启停接收监听器。
     *
     * ```kotlin
     * val transferState = observeTransferStateUseCase()
     * val incomingRequest = transferState.value.incoming
     * ```
     *
     * @return 持有最新传输快照的只读状态流，新订阅者立即获得当前值。
     */
    operator fun invoke() = transferGateway.observeTransferState()

}
