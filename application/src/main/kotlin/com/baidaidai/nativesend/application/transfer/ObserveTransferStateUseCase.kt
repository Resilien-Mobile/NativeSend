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
     * 观察接收监听器、附近设备、待确认请求及单文件进度的实时状态。
     *
     * @return 实时传输状态流；新订阅者立即获得当前服务和文件记录快照。
     */
    operator fun invoke() = transferGateway.observeTransferState()

}
