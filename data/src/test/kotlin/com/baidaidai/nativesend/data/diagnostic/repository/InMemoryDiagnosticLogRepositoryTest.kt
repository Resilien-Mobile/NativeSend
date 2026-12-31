package com.baidaidai.nativesend.data.diagnostic.repository

import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 验证日志在网络并发写入和用户清空时仍保持有序、有界且可继续观察。 */
class InMemoryDiagnosticLogRepositoryTest {

    private val repository = InMemoryDiagnosticLogRepository()
    private val entries = repository.observeEntries()

    /** 相同事件按发生次数保留，新记录排在前方，旧快照保持不变。 */
    @Test
    fun repeatedEventsRemainDistinctAndNewestFirst() {

        assertTrue(entries.value.isEmpty())
        repository.record(
            level = DiagnosticLogLevel.Debug,
            message = "刷新设备",
        )
        val firstSnapshot = entries.value
        repository.record(
            level = DiagnosticLogLevel.Debug,
            message = "刷新设备",
        )
        repository.record(
            level = DiagnosticLogLevel.Warning,
            message = "暂未发现设备",
        )

        assertEquals(1, firstSnapshot.size)
        assertEquals(listOf("暂未发现设备", "刷新设备", "刷新设备"), entries.value.map { it.message })
        assertEquals(DiagnosticLogLevel.Warning, entries.value.first().level)
        assertTrue(entries.value.all { it.timestampMillis > 0L })
        assertNewestEntryFirst()

    }

    /** 超过容量后仅淘汰最早的事件，保留最近 500 条。 */
    @Test
    fun retainsOnlyMostRecentEntries() {

        repeat(times = 520) { index ->

            repository.record(
                level = DiagnosticLogLevel.Info,
                message = "事件 $index",
            )

        }
        assertEquals(500, entries.value.size)
        assertEquals("事件 519", entries.value.first().message)
        assertEquals("事件 20", entries.value.last().message)

    }

    /** 同一观察者清空后仍可看到新记录，标识不会与旧记录冲突。 */
    @Test
    fun clearPreservesObserversAndDoesNotReuseIdentifiers() {

        repository.record(
            level = DiagnosticLogLevel.Error,
            message = "连接失败",
        )
        val previousEntry = entries.value.single()
        repository.clear()
        assertTrue(entries.value.isEmpty())

        repository.record(
            level = DiagnosticLogLevel.Info,
            message = "重新连接",
        )
        assertTrue(entries.value.single().id > previousEntry.id)
        assertEquals("重新连接", entries.value.single().message)

    }

    /** 模拟多个发现和收发任务同时发布事件，容量内不丢失记录或重复分配标识。 */
    @Test
    fun concurrentWritersPublishEveryEventInIdentifierOrder() {

        runBlocking {

            repeat(times = 8) { writer ->

                launch(context = Dispatchers.Default) {

                    repeat(times = 50) { event ->

                        repository.record(
                            level = DiagnosticLogLevel.Info,
                            message = "任务 $writer 事件 $event",
                        )

                    }

                }

            }

        }
        val snapshot = entries.value
        assertEquals(400, snapshot.size)
        assertEquals(400, snapshot.distinctBy { it.message }.size)
        assertNewestEntryFirst()

    }

    /** 限制单条长度并消除换行，截断时保留完整字符。 */
    @Test
    fun messagesStayOnOneLineAndRespectTheLengthLimit() {

        repository.record(
            level = DiagnosticLogLevel.Debug,
            message = "一\r\n二\u2028三\u2029四\t五",
        )
        assertEquals("一 二 三 四 五", entries.value.single().message)

        val prefix = "字".repeat(n = 511)
        repository.record(
            level = DiagnosticLogLevel.Debug,
            message = prefix + "📱更多内容",
        )
        assertEquals(prefix, entries.value.first().message)

    }

    /** 相邻记录的标识应严格递减，避免并发下的重复或乱序。 */
    private fun assertNewestEntryFirst() {

        val identifiersDecrease = entries.value
            .zipWithNext()
            .all { (newer, older) -> newer.id > older.id }
        assertTrue(identifiersDecrease)

    }

}
