package com.baidaidai.nativesend.domain.diagnostic.repository

import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogEntry
import kotlinx.coroutines.flow.StateFlow

/** 提供当前进程的诊断记录。日志不写入磁盘，退出日志页面不影响记录。 */
interface DiagnosticLogRepository {

    /**
     * 观察最新在前的只读日志快照，所有订阅者共享同一份记录。
     *
     * ```kotlin
     * val entries = diagnosticLogRepository.observeEntries()
     * ```
     *
     * @return 最近 500 条记录及后续变化，无记录时为空列表。
     */
    fun observeEntries(): StateFlow<List<DiagnosticLogEntry>>

    /**
     * 清空当前全部记录，保留现有订阅和后续记录能力。可与后台写入并发调用。
     *
     * ```kotlin
     * diagnosticLogRepository.clear()
     * ```
     */
    fun clear()

}
