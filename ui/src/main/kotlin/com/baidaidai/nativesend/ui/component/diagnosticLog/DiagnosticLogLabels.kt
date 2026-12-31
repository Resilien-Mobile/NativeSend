package com.baidaidai.nativesend.ui.component.diagnosticLog

import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogEntry
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val logTimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.ROOT)

/** 保持筛选器、日志条目和剪贴板中的级别名称一致。 */
val DiagnosticLogLevel.label: String
    get() = when (this) {

        DiagnosticLogLevel.Debug -> "调试"
        DiagnosticLogLevel.Info -> "信息"
        DiagnosticLogLevel.Warning -> "警告"
        DiagnosticLogLevel.Error -> "错误"

    }

/** 用设备本地时间展示日志精确到毫秒的写入时刻。 */
val DiagnosticLogEntry.timeLabel: String
    get() = Instant
        .ofEpochMilli(timestampMillis)
        .atZone(ZoneId.systemDefault())
        .format(logTimeFormat)
