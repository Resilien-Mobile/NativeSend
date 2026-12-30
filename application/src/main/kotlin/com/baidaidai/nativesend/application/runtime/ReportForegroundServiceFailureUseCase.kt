package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import javax.inject.Inject

/**
 * 上报前台服务领域错误，并由协调器关闭持久化启用状态。
 *
 * @property transferRuntimeCoordinator 负责撤销服务启用偏好并将失败交给界面错误通道的进程级协调器。
 */
class ReportForegroundServiceFailureUseCase @Inject constructor(
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
) {

    /**
     * 在进程作用域异步撤销前台服务启用偏好并上报失败。若偏好更新也失败，原始错误和保存失败说明会合并上报。
     *
     * ```kotlin
     * reportForegroundServiceFailureUseCase(failure = serviceFailure)
     * ```
     *
     * @param failure 服务启动、通知更新或停止失败时产生的 [RuntimeError]，携带可展示的说明和诊断原因。
     */
    operator fun invoke(
        failure: RuntimeError
    ) = transferRuntimeCoordinator.reportForegroundServiceFailure(failure = failure)

}
