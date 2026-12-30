package com.baidaidai.nativesend.application.transfer

import com.baidaidai.nativesend.application.runtime.TransferRuntimeCoordinator
import javax.inject.Inject

/**
 * 观察仅在界面可见时完成的接收事件，复用运行时广播而不争抢系统通知的接收队列。
 *
 * @property transferRuntimeCoordinator 将单一接收事件消费结果分发给前台界面的运行时协调器。
 */
class ObserveForegroundReceivedFilesUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 观察运行时在界面可见时分发的文件保存事件。只有订阅期间的新事件会送达。
     * 此流与接收完成通知共用运行时的分发结果，取消订阅不会影响系统通知。
     *
     * ```kotlin
     * val receivedTexts = observeForegroundReceivedFilesUseCase()
     *     .filter { record -> record.mimeType.startsWith(prefix = "text/", ignoreCase = true) }
     * ```
     *
     * @return 已提交保存的接收记录广播流，不重放订阅前或后台接收的记录。
     */
    operator fun invoke() = transferRuntimeCoordinator.foregroundReceivedFiles

}
