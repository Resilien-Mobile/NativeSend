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
     * 提供前台完成接收的实时事件，不重放后台收到或过去已经处理的文件。
     *
     * @return 仅在界面可见时发布且已经提交保存的接收记录广播流。
     */
    operator fun invoke() = transferRuntimeCoordinator.foregroundReceivedFiles

}
