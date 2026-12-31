package com.baidaidai.nativesend.application.diagnostic

import com.baidaidai.nativesend.domain.diagnostic.repository.DiagnosticLogRepository
import javax.inject.Inject

/**
 * 清除所有级别的诊断日志，不影响设备发现和传输记录。
 *
 * @property diagnosticLogRepository 提供当前进程的日志清理能力。
 */
class ClearDiagnosticLogUseCase @Inject constructor(
    private val diagnosticLogRepository: DiagnosticLogRepository,
) {

    /**
     * 用户确认后调用 `clearDiagnosticLogUseCase()`，清除当前记录，后续事件继续正常写入。
     */
    operator fun invoke() = diagnosticLogRepository.clear()

}
