package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.file.gateway.FileGateway
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.repository.SettingPreferencesRepository
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.FileSelectionResult
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.domain.transfer.repository.TransferHistoryRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferRuntimeCoordinatorTest {
    @Test
    fun aVisibleAppReceivesWithoutOptingIntoABackgroundService() =
        runTest {
            val fixture = Fixture(dispatcher = UnconfinedTestDispatcher(testScheduler))
            try {
                fixture.runtime.initialize()
                runCurrent()
                assertFalse(fixture.transfer.state.value.isRunning)

                fixture.runtime.syncUiVisibility(isVisible = true)
                runCurrent()
                assertTrue(fixture.transfer.state.value.isRunning)
                assertEquals(
                    0,
                    fixture.foreground.startCount,
                )

                fixture.runtime.syncUiVisibility(isVisible = false)
                runCurrent()
                assertFalse(fixture.transfer.state.value.isRunning)
                assertEquals(
                    0,
                    fixture.foreground.startCount,
                )
            } finally {
                fixture.close()
            }
        }

    @Test
    fun aBackgroundServerNeedsBothExplicitPreferenceAndRunningService() =
        runTest {
            val fixture =
                Fixture(
                    dispatcher = UnconfinedTestDispatcher(testScheduler),
                    initialSettings = AppSettings(isForegroundServiceEnabled = true),
                )
            try {
                fixture.runtime.syncUiVisibility(isVisible = true)
                fixture.runtime.initialize()
                runCurrent()
                assertEquals(
                    1,
                    fixture.foreground.startCount,
                )
                assertTrue(fixture.transfer.state.value.isRunning)

                // A requested service is not yet a running foreground service.
                fixture.runtime.syncUiVisibility(isVisible = false)
                runCurrent()
                assertFalse(fixture.transfer.state.value.isRunning)

                fixture.runtime.syncForegroundServiceState(isRunning = true)
                runCurrent()
                assertTrue(fixture.transfer.state.value.isRunning)
                assertEquals(
                    1,
                    fixture.foreground.startCount,
                )

                fixture.settings.syncSettings {
                    it.copy(isForegroundServiceEnabled = false)
                }
                runCurrent()
                assertFalse(fixture.transfer.state.value.isRunning)
                assertTrue(fixture.foreground.stopCount > 0)
                assertFalse(fixture.settings.state.value.isAutoSaveEnabled)

                fixture.runtime.syncForegroundServiceState(isRunning = false)
                runCurrent()
                assertFalse(fixture.transfer.state.value.isRunning)
            } finally {
                fixture.close()
            }
        }

    @Test
    fun initializationSubscribesOnceAndOnlyNewOptedInReceivesNotify() =
        runTest {
            val oldRecord = completed(id = "already-saved")
            val fixture =
                Fixture(
                    dispatcher = UnconfinedTestDispatcher(testScheduler),
                    initialSettings = AppSettings(isReceiveNotificationEnabled = true),
                    initialTransferState = TransferState(transfers = listOf(oldRecord)),
                    initialHistory = listOf(oldRecord),
                )
            try {
                fixture.runtime.initialize()
                fixture.runtime.initialize()
                runCurrent()
                assertEquals(
                    1,
                    fixture.files.cleanupCount,
                )
                assertTrue(fixture.notifications.posted.isEmpty())

                val first = completed(id = "new-receive")
                fixture.transfer.received.emit(first)
                runCurrent()
                assertEquals(
                    listOf(first),
                    fixture.notifications.posted,
                )

                fixture.settings.syncSettings {
                    it.copy(isReceiveNotificationEnabled = false)
                }
                runCurrent()
                fixture.transfer.received.emit(completed(id = "received-while-disabled"))
                runCurrent()
                fixture.settings.syncSettings {
                    it.copy(isReceiveNotificationEnabled = true)
                }
                runCurrent()
                assertEquals(
                    listOf(first),
                    fixture.notifications.posted,
                )

                val next = completed(id = "next-new-receive")
                fixture.runtime.initialize()
                fixture.transfer.received.emit(next)
                runCurrent()
                assertEquals(
                    listOf(
                        first,
                        next,
                    ),
                    fixture.notifications.posted,
                )
                assertEquals(
                    1,
                    fixture.files.cleanupCount,
                )
            } finally {
                fixture.close()
            }
        }

    @Test
    fun clearingHistoryKeepsActiveWorkAndCannotRestoreClearedEngineSnapshots() =
        runTest {
            val finished = completed(id = "finished")
            val saved = completed(id = "saved-before-process")
            val active =
                completed(id = "active").copy(
                    status = TransferStatus.Transferring,
                    transferredBytes = 3,
                )
            val fixture =
                Fixture(
                    dispatcher = UnconfinedTestDispatcher(testScheduler),
                    initialTransferState =
                    TransferState(
                        transfers =
                        listOf(
                            finished,
                            active,
                        ),
                    ),
                    initialHistory = listOf(saved),
                )
            try {
                fixture.runtime.syncUiVisibility(isVisible = true)
                fixture.runtime.initialize()
                runCurrent()
                assertEquals(
                    setOf(
                        finished.id,
                        saved.id,
                        active.id,
                    ),
                    fixture.runtime.history.value
                        .map {
                            it.id
                        }.toSet(),
                )

                fixture.runtime.clearHistory()
                runCurrent()
                assertEquals(
                    listOf(active),
                    fixture.runtime.history.value,
                )
                assertTrue(
                    fixture.history.state.value
                        .isEmpty(),
                )

                val progressed = active.copy(transferredBytes = 7)
                fixture.transfer.state.value =
                    fixture.transfer.state.value.copy(
                        transfers =
                        listOf(
                            finished,
                            progressed,
                        ),
                    )
                runCurrent()
                assertEquals(
                    listOf(progressed),
                    fixture.runtime.history.value,
                )
                assertTrue(
                    fixture.history.state.value
                        .isEmpty(),
                )

                val newlyCompleted =
                    progressed.copy(
                        status = TransferStatus.Completed,
                        transferredBytes = progressed.totalBytes,
                    )
                fixture.transfer.state.value =
                    fixture.transfer.state.value.copy(
                        transfers =
                        listOf(
                            finished,
                            newlyCompleted,
                        ),
                    )
                runCurrent()
                assertEquals(
                    listOf(newlyCompleted),
                    fixture.runtime.history.value,
                )
                assertEquals(
                    listOf(newlyCompleted),
                    fixture.history.state.value,
                )
            } finally {
                fixture.close()
            }
        }

    @Test
    fun clearingHistoryWaitsForAnOlderSaveAndKeepsThePersistedLedgerEmpty() =
        runTest {
            val finished = completed(id = "save-in-flight")
            val fixture =
                Fixture(
                    dispatcher = UnconfinedTestDispatcher(testScheduler),
                    initialTransferState = TransferState(transfers = listOf(finished)),
                )
            val saveStarted = CompletableDeferred<Unit>()
            val releaseSave = CompletableDeferred<Unit>()
            fixture.history.beforeSync = { records ->
                if (records.isNotEmpty() && !saveStarted.isCompleted) {
                    saveStarted.complete(Unit)
                    releaseSave.await()
                }
            }
            try {
                fixture.runtime.initialize()
                runCurrent()
                assertTrue(
                    "The old save must have captured its records before clearing starts",
                    saveStarted.isCompleted,
                )

                val clearing =
                    async {
                        fixture.runtime.clearHistory()
                    }
                runCurrent()
                assertFalse(
                    "Clearing must wait for the in-flight save instead of being overwritten by it",
                    clearing.isCompleted,
                )

                releaseSave.complete(Unit)
                clearing.await()
                runCurrent()
                assertTrue(
                    fixture.history.state.value
                        .isEmpty(),
                )
                assertTrue(
                    fixture.runtime.history.value
                        .isEmpty(),
                )
                assertEquals(
                    listOf(finished),
                    fixture.transfer.state.value.transfers,
                )
            } finally {
                releaseSave.complete(Unit)
                fixture.close()
            }
        }

    private fun completed(id: String) =
        TransferRecord(
            id = id,
            fileName = "$id.txt",
            peerName = "Test peer",
            direction = Direction.Receive,
            totalBytes = 10,
            transferredBytes = 10,
            status = TransferStatus.Completed,
            uri = "content://test-received/$id",
            mimeType = "text/plain",
        )

    private class Fixture(
        dispatcher: CoroutineDispatcher,
        initialSettings: AppSettings = AppSettings(),
        initialTransferState: TransferState = TransferState(),
        initialHistory: List<TransferRecord> = emptyList(),
    ) {
        private val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val transfer = FakeTransferGateway(initial = initialTransferState)
        val settings = FakeSettingsRepository(initial = initialSettings)
        val history = FakeHistoryRepository(initial = initialHistory)
        val foreground = FakeForegroundServiceGateway()
        val notifications = FakeNotificationGateway()
        val files = FakeFileGateway()
        val runtime =
            TransferRuntimeCoordinator(
                transferGateway = transfer,
                settingPreferencesRepository = settings,
                transferHistoryRepository = history,
                foregroundServiceGateway = foreground,
                notificationGateway = notifications,
                fileGateway = files,
                applicationScope = scope,
            )

        fun close() = scope.cancel()
    }

    private class FakeSettingsRepository(
        initial: AppSettings,
    ) : SettingPreferencesRepository {
        val state = MutableStateFlow(initial)

        override fun observeSettings(): Flow<AppSettings> = state

        override suspend fun syncSettings(transform: (AppSettings) -> AppSettings) = state.update(transform)
    }

    private class FakeHistoryRepository(
        initial: List<TransferRecord>,
    ) : TransferHistoryRepository {
        val state = MutableStateFlow(initial)
        var beforeSync: (suspend (List<TransferRecord>) -> Unit)? = null

        override fun observeTransfers(): Flow<List<TransferRecord>> = state

        override suspend fun syncTransfers(records: List<TransferRecord>) {
            beforeSync?.invoke(records)
            state.value = records
        }
    }

    private class FakeTransferGateway(
        initial: TransferState,
    ) : TransferGateway {
        val state = MutableStateFlow(initial)
        val received = MutableSharedFlow<TransferRecord>(extraBufferCapacity = 8)

        override fun observeTransferState(): StateFlow<TransferState> = state

        override fun observeReceivedFiles(): Flow<TransferRecord> = received

        override suspend fun start(settings: AppSettings) {
            state.update {
                it.copy(isRunning = true)
            }
        }

        override fun stop() {
            state.update {
                it.copy(isRunning = false)
            }
        }

        override fun syncSettings(settings: AppSettings) = Unit

        override fun refresh() = Unit

        override suspend fun registerPeer(address: String) = Unit

        override suspend fun send(
            peer: Peer,
            files: List<SharedFile>,
            pin: String?,
        ) = Unit

        override fun respondToRequest(
            requestId: String,
            isAccepted: Boolean,
        ) = Unit

        override fun abortTransfer(transferId: String) = Unit

        override fun dismissError() = Unit
    }

    private class FakeForegroundServiceGateway : ForegroundServiceGateway {
        var startCount = 0
        var stopCount = 0

        override fun hasNetworkPermission() = true

        override fun startForegroundService() {
            startCount++
        }

        override fun stopForegroundService() {
            stopCount++
        }
    }

    private class FakeNotificationGateway : NotificationGateway {
        val posted = mutableListOf<TransferRecord>()

        override fun canPostReceiveNotifications() = true

        override fun postReceivedFileNotification(record: TransferRecord): Boolean {
            posted += record
            return true
        }
    }

    private class FakeFileGateway : FileGateway {
        var cleanupCount = 0

        override suspend fun prepareSharedFiles(uris: List<String>) = FileSelectionResult(files = emptyList())

        override suspend fun cleanupExpiredSharedFiles() {
            cleanupCount++
        }
    }
}
