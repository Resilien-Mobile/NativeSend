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
     * 上报前台服务领域错误，并由协调器关闭持久化启用状态。
     *
     * @param failure 服务启动、通知更新或停止失败时已转换的领域错误；保留原始原因供界面确认。
     */
    operator fun invoke(
        failure: RuntimeError
    ) = transferRuntimeCoordinator.reportForegroundServiceFailure(failure = failure)

}
