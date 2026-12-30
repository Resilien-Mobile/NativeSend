package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Result
import javax.inject.Inject

/**
 * 校验待发送内容后启动目标设备的一次文件发送批次，失败返回传输领域错误。
 *
 * @property transferGateway 执行目标设备身份确认、接收协商与逐文件上传的传输适配接口。
 */
class SendFilesUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 校验待发送清单，向对端协商接收并上传获准的共享项。部分文件被拒绝时仍可能有其他文件发送成功。
     * 如需查看单项结果，可通过 [ObserveTransferStateUseCase] 观察记录。
     *
     * ```kotlin
     * val sendResult = sendFilesUseCase(
     *     peer = selectedPeer,
     *     files = selectedFiles,
     *     pin = receiverPin,
     * )
     * ```
     *
     * @param peer 目标设备，提供局域网 HTTP 连接地址和端口。
     * @param files 已解析且可读取的共享项快照。必须至少包含一项，文件长度应为已知的非负值。
     * @param pin 接收端要求的可选 PIN，未启用校验时可传 null。
     * @param onSessionStarted 在 IO 线程登记完本批次的全部等待记录后回调一次本机会话标识。
     * 可据此观察该批次的进度或请求取消。校验失败时不会触发，回调应及时返回。
     * @return 对端已接收全部共享项时返回 `Ok(Unit)`。清单无效、设备已变化、接收方拒绝、用户主动取消或上传失败时返回 [TransferError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播，区别于 [AbortTransferUseCase] 的主动撤销。
     */
    suspend operator fun invoke(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
        onSessionStarted: (String) -> Unit = {},
    ): Result<Unit, TransferError> {

        if (files.isEmpty()) {

            return Err(error = TransferError(message = "请先选择文件、照片或文本"))

        }
        // 用户确认期间可能已更换网络。不同局域网里同一个 IP 可能属于其他设备。
        val isPeerStillAvailable = transferGateway
            .observeTransferState()
            .value
            .peers
            .any { discoveredPeer ->

                discoveredPeer.id == peer.id && discoveredPeer.ip == peer.ip && discoveredPeer.port == peer.port

            }
        if (!isPeerStillAvailable) {

            return Err(error = TransferError(message = "网络或设备已变化，请重新选择设备"))

        }
        return transferGateway.send(
            peer = peer,
            files = files,
            pin = pin,
            onSessionStarted = onSessionStarted,
        )

    }

}
