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
     * 用户手动连接设备时使用。去除地址首尾空白后发起注册，成功发现的对端会进入附近设备列表。
     *
     * ```kotlin
     * val registrationResult = registerPeerUseCase(address = "192.168.1.10:53317")
     * ```
     *
     * @param address 用户输入的设备地址，可携带端口。空白输入不会发起网络请求。
     * @return 设备注册结果。地址无效、连接或身份交换失败时返回 [TransferError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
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
