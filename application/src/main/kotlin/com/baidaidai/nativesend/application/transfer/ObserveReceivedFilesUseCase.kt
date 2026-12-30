package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import javax.inject.Inject

/**
 * 观察已成功保存的接收文件事件，不重放历史传输状态。
 *
 * @property transferGateway 提供已提交保存的单文件接收事件的传输适配接口。
 */
class ObserveReceivedFilesUseCase @Inject constructor(
    private val transferGateway: TransferGateway,
) {

    /**
     * 观察已成功保存的接收文件事件，不重放历史传输状态。
     *
     * @return 文件成功保存后发出的单次事件流；每个事件携带可用于通知及打开文件的传输记录。
     */
    operator fun invoke() = transferGateway.observeReceivedFiles()

}
