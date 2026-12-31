package com.baidaidai.nativesend.domain.diagnostic.model

/**
 * 当前应用进程中的一条诊断记录。
 *
 * @property id 按写入顺序递增的进程内标识，清空后也不复用。
 * @property timestampMillis 写入时的 Unix 毫秒时间。系统时钟调整不影响记录顺序。
 * @property level 供日志界面区分和筛选事件的级别。
 * @property message 可供用户查看和复制的单行摘要，不包含用户内容或凭据。
 */
data class DiagnosticLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val level: DiagnosticLogLevel,
    val message: String,
)
