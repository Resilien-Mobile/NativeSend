package com.baidaidai.nativesend.data.diagnostic.repository

import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogEntry
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.domain.diagnostic.repository.DiagnosticLogRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val MAX_LOG_ENTRIES = 500
private const val MAX_MESSAGE_LENGTH = 512
private val controlCharacters = Regex(pattern = """[\p{Cc}\p{Zl}\p{Zp}]+""")

/** 在进程内保留最近的诊断事件，只有数据层能写入，不依赖界面或磁盘。 */
@Singleton
class InMemoryDiagnosticLogRepository @Inject constructor() : DiagnosticLogRepository {

    // 只读快照与写入顺序
    private val mutableEntries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    private val entries = mutableEntries.asStateFlow()
    private var lastEntryId = 0L

    /** 订阅同一份日志快照，旧快照不会随写入或清空而变化。 */
    override fun observeEntries(): StateFlow<List<DiagnosticLogEntry>> = entries

    // 写入和清空共用实例锁，防止并发分配相同标识或将清空前的快照重新发布。
    /**
     * 按写入顺序发布新记录，达到上限时淘汰最旧的记录。相同摘要也保留每次发生的时间。
     *
     * @param level 当前事件的诊断级别。
     * @param message 调用方已脱敏的事件摘要。这里只限制长度和换行，禁止传入请求正文、凭据或原始异常消息。
     */
    @Synchronized
    internal fun record(
        level: DiagnosticLogLevel,
        message: String,
    ) {

        val entry = DiagnosticLogEntry(
            id = ++lastEntryId,
            timestampMillis = System.currentTimeMillis(),
            level = level,
            message = message.toSingleLineSummary(),
        )
        val previousEntries = mutableEntries.value
        val retainedCount = minOf(previousEntries.size, MAX_LOG_ENTRIES - 1)
        mutableEntries.value = buildList(capacity = retainedCount + 1) {

            add(entry)
            addAll(previousEntries.subList(0, retainedCount))

        }

    }

    /** 原子移除已写入的全部记录，不重置标识序列或中断后续观察。 */
    @Synchronized
    override fun clear() {

        mutableEntries.value = emptyList()

    }

    /** 限制单条记录的内存占用，避免截断代理对或让换行混入复制的日志。 */
    private fun String.toSingleLineSummary(): String {

        val prefix = take(n = MAX_MESSAGE_LENGTH)
        val summary = if (prefix.lastOrNull()?.isHighSurrogate() == true) prefix.dropLast(n = 1) else prefix
        return summary.replace(
            regex = controlCharacters,
            replacement = " ",
        )

    }

}
