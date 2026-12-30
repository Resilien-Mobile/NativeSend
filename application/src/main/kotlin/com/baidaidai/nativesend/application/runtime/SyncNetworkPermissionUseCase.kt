package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 让界面和监听器共享同一份本地网络授权快照。
 *
 * @property transferRuntimeCoordinator 持有授权状态并根据最新授权协调服务。
 */
class SyncNetworkPermissionUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /** 只读授权状态，初始值来自系统查询。 */
    val hasLocalNetworkPermission = transferRuntimeCoordinator.hasLocalNetworkPermission

    /**
     * 在系统授权回流、服务恢复或使用网络前刷新授权。授权变化会触发监听器与前台服务策略重算。
     *
     * ```kotlin
     * if (!syncNetworkPermissionUseCase()) requestLocalNetworkPermission()
     * ```
     *
     * @return 系统当前是否允许访问局域网，同步的授权状态可通过 [hasLocalNetworkPermission] 持续观察。
     */
    operator fun invoke(): Boolean = transferRuntimeCoordinator.syncLocalNetworkPermission()

}
