package com.baidaidai.nativesend.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.baidaidai.nativesend.ui.screens.NativeSendApp
import com.baidaidai.nativesend.ui.theme.NativesendTheme
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppTab
import com.baidaidai.nativesend.ui.uistate.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NativeSendUiTest {
    @get:Rule
    val compose = createComposeRule()

    private fun launch(initial: AppUiState = AppUiState()): RecordingActions {
        val state = mutableStateOf(initial)
        val actions = RecordingActions(state = state)
        compose.setContent {
            NativesendTheme(dynamicColor = false) {
                NativeSendApp(
                    state = state.value,
                    actions = actions,
                )
            }
        }
        return actions
    }

    @Test
    fun fileAndMediaTilesOpenTheSystemPickerActions() {
        val actions = launch()
        compose
            .onNodeWithText(
                "文件",
                useUnmergedTree = true,
            ).performClick()
        compose
            .onNodeWithText(
                "照片",
                useUnmergedTree = true,
            ).performClick()
        compose.runOnIdle {
            assertEquals(
                listOf(
                    "pickFiles",
                    "pickMedia",
                ),
                actions.events,
            )
        }
    }

    @Test
    fun textComposerAddsTheWrittenText() {
        val actions = launch()
        compose
            .onNodeWithText(
                "文字",
                useUnmergedTree = true,
            ).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("身边分享，无需云端")
        compose.onNodeWithText("添加").performClick()
        compose.runOnIdle {
            assertEquals(
                "身边分享，无需云端",
                actions.addedText,
            )
        }
        compose.onNodeWithText("发送文字").assertDoesNotExist()
    }

    @Test
    fun receivingRequiresExplicitAcceptance() {
        val actions = launch(initial = incomingState())
        compose.onNodeWithText("接收来自 测试电脑 的文件？").assertIsDisplayed()
        compose.runOnIdle {
            assertNull(actions.receiveResponse)
        }
        compose.onNodeWithText("接收文件").performClick()
        compose.runOnIdle {
            assertEquals(
                "request-1" to true,
                actions.receiveResponse,
            )
        }
        compose.onNodeWithText("接收文件").assertDoesNotExist()
    }

    @Test
    fun receivingCanBeRejected() {
        val actions = launch(initial = incomingState())
        compose.onNodeWithText("拒绝").performClick()
        compose.runOnIdle {
            assertEquals(
                "request-1" to false,
                actions.receiveResponse,
            )
        }
    }

    @Test
    fun settingsNavigationAndReceiveToggleAreConnected() {
        val actions = launch()
        compose
            .onNodeWithText(
                "设置",
                useUnmergedTree = true,
            ).performClick()
        compose.onNodeWithText("允许接收文件").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(
                AppTab.Settings,
                actions.state.value.tab,
            )
            assertFalse(actions.state.value.settings.isReceiveEnabled)
        }
    }

    @Test
    fun automaticSavingAndForegroundServiceRequireExplicitSwitches() {
        val actions = launch(initial = AppUiState(tab = AppTab.Settings))
        compose.onNodeWithText("自动保存文件").performScrollTo().assertIsOff()
        compose.onNodeWithText("前台接收服务").performScrollTo().assertIsOff()
        compose.runOnIdle {
            assertFalse(actions.state.value.settings.isAutoSaveEnabled)
            assertFalse(actions.state.value.settings.isForegroundServiceEnabled)
            assertTrue(actions.events.isEmpty())
        }
        compose.onNodeWithText("自动保存文件").performScrollTo().performClick()
        compose.onNodeWithText("自动保存文件").assertIsOn()
        compose.runOnIdle {
            assertEquals(
                listOf("isAutoSaveEnabled:true"),
                actions.events,
            )
        }
    }

    @Test
    fun foregroundServiceEnforcesAutomaticSavingAndRestoresTheIndependentChoice() {
        val actions = launch(initial = AppUiState(tab = AppTab.Settings))
        compose.onNodeWithText("前台接收服务").performScrollTo().performClick()
        compose
            .onNodeWithText("自动保存文件")
            .performScrollTo()
            .assertIsOn()
            .assertIsNotEnabled()
        compose.onNodeWithText("前台服务开启时自动保存始终启用").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(actions.state.value.settings.isForegroundServiceEnabled)
            assertTrue(actions.state.value.settings.isReceiveEnabled)
            assertFalse(actions.state.value.settings.isAutoSaveEnabled)
        }
        compose.onNodeWithText("前台接收服务").performScrollTo().performClick()
        compose.onNodeWithText("自动保存文件").performScrollTo().assertIsOff()
        compose.runOnIdle {
            assertEquals(
                listOf(
                    "foregroundService:true",
                    "foregroundService:false",
                ),
                actions.events,
            )
        }
    }

    @Test
    fun receiverExplainsTheRunningServerMode() {
        launch(
            initial =
            AppUiState(
                tab = AppTab.Receive,
                transferState = TransferState(isRunning = true),
                settings = AppSettings(isForegroundServiceEnabled = true),
                isForegroundServiceRunning = true,
            ),
        )
        compose.onNodeWithText("服务器接收已开启").assertIsDisplayed()
        compose.onNodeWithText("在其他设备选择下面的名称，\n收到的文件会直接保存到指定位置。").assertIsDisplayed()
        compose.onNodeWithText("前台服务运行中").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun receptionNotificationsAreOffByDefault() {
        val actions = launch(initial = AppUiState(tab = AppTab.Settings))
        compose
            .onNodeWithText("接收完成通知")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsOff()
        compose.onNodeWithText("每收到一个文件、图片或文本后通知我").assertIsDisplayed()
        compose.runOnIdle {
            assertFalse(actions.state.value.settings.isReceiveNotificationEnabled)
            assertTrue(actions.events.isEmpty())
        }
    }

    @Test
    fun receptionNotificationSwitchEmitsOneActionForEachChange() {
        val actions = launch(initial = AppUiState(tab = AppTab.Settings))
        compose.onNodeWithText("接收完成通知").performScrollTo().performClick()
        compose.onNodeWithText("接收完成通知").assertIsOn()
        compose.onNodeWithText("接收完成通知").performClick()
        compose.onNodeWithText("接收完成通知").assertIsOff()
        compose.runOnIdle {
            assertFalse(actions.state.value.settings.isReceiveNotificationEnabled)
            assertEquals(
                listOf(
                    "receiveNotifications:true",
                    "receiveNotifications:false",
                ),
                actions.events,
            )
        }
    }

    @Test
    fun receptionNotificationsRemainIndependentWhileTheServerRuns() {
        val actions =
            launch(
                initial =
                AppUiState(
                    tab = AppTab.Settings,
                    settings = AppSettings(isForegroundServiceEnabled = true),
                    isForegroundServiceRunning = true,
                ),
            )
        compose
            .onNodeWithText("自动保存文件")
            .performScrollTo()
            .assertIsOn()
            .assertIsNotEnabled()
        compose
            .onNodeWithText("接收完成通知")
            .performScrollTo()
            .assertIsOff()
            .assertIsEnabled()
            .performClick()
        compose.onNodeWithText("接收完成通知").assertIsOn()
        compose.runOnIdle {
            assertTrue(actions.state.value.settings.isForegroundServiceEnabled)
            assertTrue(actions.state.value.settings.isReceiveNotificationEnabled)
            assertFalse(actions.state.value.settings.isAutoSaveEnabled)
            assertEquals(
                listOf("receiveNotifications:true"),
                actions.events,
            )
        }
    }

    @Test
    fun anActiveTransferCanBeCancelled() {
        val transfer =
            TransferRecord(
                id = "transfer-42",
                fileName = "presentation.pdf",
                peerName = "工作电脑",
                direction = Direction.Send,
                totalBytes = 4096,
                transferredBytes = 2048,
                status = TransferStatus.Transferring,
            )
        val actions =
            launch(
                initial =
                AppUiState(
                    transferState =
                    TransferState(
                        isRunning = true,
                        transfers = listOf(transfer),
                    ),
                ),
            )
        compose.onNodeWithContentDescription("取消传输").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(
                "transfer-42",
                actions.cancelledTransfer,
            )
        }
    }

    @Test
    fun aCompletedReceivedFileCanBeOpenedFromHistory() {
        val transfer =
            TransferRecord(
                id = "received-1",
                fileName = "notes.txt",
                peerName = "工作电脑",
                direction = Direction.Receive,
                totalBytes = 100,
                transferredBytes = 100,
                status = TransferStatus.Completed,
                uri = "content://com.example.provider/notes.txt",
                mimeType = "text/plain",
            )
        val actions =
            launch(
                initial =
                AppUiState(
                    tab = AppTab.History,
                    history = listOf(transfer),
                ),
            )
        compose.onNodeWithText("notes.txt").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(
                transfer.uri to "text/plain",
                actions.openedFile,
            )
        }
    }

    @Test
    fun clearingHistoryDoesNotRestoreRecordsFromTheEngineSnapshot() {
        val transfer =
            TransferRecord(
                id = "cleared-1",
                fileName = "clear-me.txt",
                peerName = "工作电脑",
                direction = Direction.Receive,
                totalBytes = 12,
                transferredBytes = 12,
                status = TransferStatus.Completed,
            )
        val actions =
            launch(
                initial =
                AppUiState(
                    tab = AppTab.History,
                    transferState = TransferState(transfers = listOf(transfer)),
                    history = listOf(transfer),
                ),
            )
        compose.onNodeWithContentDescription("清空记录").performClick()
        compose.onNodeWithText("清空记录").performClick()
        compose.onNodeWithText("还没有传输记录").assertIsDisplayed()
        compose.onNodeWithText("clear-me.txt").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(
                listOf(transfer),
                actions.state.value.transferState.transfers,
            )
        }
    }

    private fun incomingState(): AppUiState {
        val peer =
            Peer(
                fingerprint = "peer-id",
                alias = "测试电脑",
                ip = "192.168.1.10",
                deviceType = "desktop",
            )
        return AppUiState(
            transferState =
            TransferState(
                isRunning = true,
                incoming =
                IncomingRequest(
                    id = "request-1",
                    peer = peer,
                    files =
                    listOf(
                        SharedFile(
                            name = "test.txt",
                            size = 12,
                            mimeType = "text/plain",
                        ),
                    ),
                ),
            ),
        )
    }

    private class RecordingActions(
        val state: MutableState<AppUiState>,
    ) : AppActions {
        val events = mutableListOf<String>()
        var addedText: String? = null
        var receiveResponse: Pair<String, Boolean>? = null
        var cancelledTransfer: String? = null
        var openedFile: Pair<String?, String>? = null

        override fun selectTab(tab: AppTab) {
            state.value = state.value.copy(tab = tab)
        }

        override fun pickFiles() {
            events += "pickFiles"
        }

        override fun pickMedia() {
            events += "pickMedia"
        }

        override fun addText(text: String) {
            addedText = text
        }

        override fun removeFile(id: String) {}

        override fun clearSelection() {}

        override fun send(
            peer: Peer,
            pin: String?,
        ) {}

        override fun refresh() {}

        override fun connect(address: String) {}

        override fun respondToRequest(
            id: String,
            accept: Boolean,
        ) {
            receiveResponse = id to accept
            state.value = state.value.copy(transferState = state.value.transferState.copy(incoming = null))
        }

        override fun cancelTransfer(id: String) {
            cancelledTransfer = id
        }

        override fun clearHistory() {
            state.value = state.value.copy(history = emptyList())
        }

        override fun updateAlias(alias: String) {
            state.value = state.value.copy(settings = state.value.settings.copy(alias = alias))
        }

        override fun updateTheme(mode: ThemeMode) {
            state.value = state.value.copy(settings = state.value.settings.copy(themeMode = mode))
        }

        override fun updateDynamicColors(enabled: Boolean) {}

        override fun updateReceiveEnabled(enabled: Boolean) {
            state.value =
                state.value.copy(
                    settings =
                    state.value.settings.copy(
                        isReceiveEnabled = enabled,
                        isForegroundServiceEnabled = enabled && state.value.settings.isForegroundServiceEnabled,
                    ),
                )
        }

        override fun updateAutoSave(enabled: Boolean) {
            events += "isAutoSaveEnabled:$enabled"
            state.value = state.value.copy(settings = state.value.settings.copy(isAutoSaveEnabled = enabled))
        }

        override fun updateForegroundServiceEnabled(enabled: Boolean) {
            events += "foregroundService:$enabled"
            state.value =
                state.value.copy(
                    settings =
                    state.value.settings.copy(
                        isForegroundServiceEnabled = enabled,
                        isReceiveEnabled = enabled || state.value.settings.isReceiveEnabled,
                    ),
                )
        }

        override fun updateReceiveNotificationsEnabled(enabled: Boolean) {
            events += "receiveNotifications:$enabled"
            state.value = state.value.copy(settings = state.value.settings.copy(isReceiveNotificationEnabled = enabled))
        }

        override fun updateKeepScreenOn(enabled: Boolean) {}

        override fun chooseSaveFolder() {}

        override fun updatePort(port: Int) {}

        override fun dismissMessage() {}

        override fun openFile(
            uri: String,
            mimeType: String,
        ) {
            openedFile = uri to mimeType
        }

        override fun requestNetworkPermission() {}
    }
}
