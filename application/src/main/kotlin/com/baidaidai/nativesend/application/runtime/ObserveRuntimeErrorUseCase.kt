package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 观察待呈现的运行时领域错误，供设置 ViewModel 接入全局弹窗。
 *
 * @property transferRuntimeCoordinator 保存尚待界面消费的运行时错误事件的进程级协调器。
 */
class ObserveRuntimeErrorUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 观察待呈现的运行时领域错误，供设置 ViewModel 接入全局弹窗。
     *
     * @return 消费运行时领域错误队列的事件流；界面开始订阅前产生的错误会保留在队列中。
     */
    operator fun invoke() = transferRuntimeCoordinator.runtimeErrorEvents

}
