package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 校验并规范化用户输入的地址，向指定设备交换本机注册信息。
 *
 * @property transferGateway 使用规范化地址请求注册并更新附近设备状态的传输适配接口。
 */
class RegisterPeerUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 校验并规范化用户输入的地址，向指定设备交换本机注册信息。
     *
     * @param address 用户手动输入的设备地址；首尾空白会移除，空白输入不会发起网络请求。
     * @return 设备注册结果；地址为空或连接、身份交换失败时返回传输领域错误。
     */
    suspend operator fun invoke(
        address: String
    ): Result<Unit, TransferError> {

        if (address.isBlank()) {

            return Err(error = TransferError(message = "请输入设备地址"))

        }
        return transferGateway.registerPeer(address = address.trim())

    }

}
