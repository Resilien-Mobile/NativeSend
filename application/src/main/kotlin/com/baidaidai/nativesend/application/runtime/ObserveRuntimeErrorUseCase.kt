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
     * 从进程内队列提取尚未处理的错误，供设置页的错误通道统一转发。只保留一个收集者，避免错误被分流。
     *
     * ```kotlin
     * observeRuntimeErrorUseCase()
     *     .collect { error ->
     *         reportError(error = error)
     *     }
     * ```
     *
     * @return 每个错误只投递一次的事件流，订阅前产生的错误在当前进程内排队等待消费。
     */
    operator fun invoke() = transferRuntimeCoordinator.runtimeErrorEvents

}
