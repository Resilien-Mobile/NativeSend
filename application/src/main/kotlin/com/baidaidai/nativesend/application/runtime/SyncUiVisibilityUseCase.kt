package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 同步宿主界面可见性，决定普通接收服务是否需要继续运行。
 *
 * @property transferRuntimeCoordinator 根据界面可见性及前台服务状态协调接收监听器的进程级协调器。
 */
class SyncUiVisibilityUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 同步宿主界面可见性，决定普通接收服务是否需要继续运行。
     *
     * @param isVisible 宿主界面处于可见生命周期时为 true；隐藏后显式启用且已申请启动或已运行的前台服务继续维持监听。
     */
    operator fun invoke(
        isVisible: Boolean
    ) =
        transferRuntimeCoordinator.syncApplicationVisibility(isApplicationVisible = isVisible)

}
