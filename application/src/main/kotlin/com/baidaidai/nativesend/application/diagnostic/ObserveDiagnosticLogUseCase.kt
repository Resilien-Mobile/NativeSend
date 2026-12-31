package com.baidaidai.nativesend.application.diagnostic

import com.baidaidai.nativesend.domain.diagnostic.repository.DiagnosticLogRepository
import javax.inject.Inject

/**
 * 让日志页按生命周期订阅当前进程的诊断记录，离开页面不影响后台收集。
 *
 * @property diagnosticLogRepository 由记录方和查看方共享的日志仓储。
 */
class ObserveDiagnosticLogUseCase @Inject constructor(
    private val diagnosticLogRepository: DiagnosticLogRepository,
) {

    /**
     * 获取只读日志流，最新条目在前，不额外缓存一份历史。
     *
     * 示例 `val entries = observeDiagnosticLogUseCase()`
     *
     * @return 立即提供现有快照并随写入和清空更新的状态流。
     */
    operator fun invoke() = diagnosticLogRepository.observeEntries()

}
