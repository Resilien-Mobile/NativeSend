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
     * 向运行时报告宿主界面是否可见，用于协调局域网监听并选择界面弹窗或后台审批通知。
     * 在权限满足且用户已启用前台服务的情况下，已请求启动或正在运行的服务可在界面隐藏后继续维持监听。
     *
     * ```kotlin
     * syncUiVisibilityUseCase(isVisible = true)
     * ```
     *
     * @param isVisible 宿主界面开始可见时传 true，离开可见生命周期时传 false。隐藏最近任务卡片不改变这个值。
     */
    operator fun invoke(
        isVisible: Boolean
    ) =
        transferRuntimeCoordinator.syncApplicationVisibility(isApplicationVisible = isVisible)

}
