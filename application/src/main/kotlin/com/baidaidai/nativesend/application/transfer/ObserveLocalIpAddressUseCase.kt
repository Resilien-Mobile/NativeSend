package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

/**
 * 提供设置页所需的本机局域网地址，独立于接收服务的在线状态。
 *
 * @property transferGateway 仅在订阅期间观察系统分配的地址。
 */
class ObserveLocalIpAddressUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 观察本机局域网 IPv4 地址，不包含蜂窝网络和 VPN 虚拟地址。
     *
     * ```kotlin
     * val localIpAddresses = observeLocalIpAddressUseCase()
     * ```
     *
     * @return 地址变化的结果流。没有可用地址时值为 null，系统监听失败时返回传输错误。
     */
    operator fun invoke() = transferGateway.observeLocalIpAddress()

}
