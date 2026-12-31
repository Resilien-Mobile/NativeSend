package com.baidaidai.nativesend.application.runtime

import javax.inject.Inject

/**
 * 用户确认后重建局域网传输核心，沿用当前权限、前台服务策略和已保存设置。
 *
 * @property transferRuntimeCoordinator 负责串行协调重启、切换网络偏好和应用前后台变化。
 */
class RestartTransferCoreUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /** 从提交重启请求到运行策略重新生效期间为 true，供顶栏禁用重复操作。 */
    val isCoreRestarting = transferRuntimeCoordinator.isCoreRestarting

    /**
     * 调用 `restartTransferCoreUseCase()` 中止当前传输并重新建立监听和发现会话。
     * 调用方停止等待不会中断进程级重启。失败沿原有运行时错误流上报。
     */
    suspend operator fun invoke() = transferRuntimeCoordinator.restartTransferCore()

}
