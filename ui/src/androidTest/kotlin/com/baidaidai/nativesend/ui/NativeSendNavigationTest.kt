package com.baidaidai.nativesend.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.ui.screens.NativeSendApp
import com.baidaidai.nativesend.ui.theme.NativesendTheme
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppTab
import com.baidaidai.nativesend.ui.uistate.AppUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Regression coverage for the Navigation3 back stack and destination-owned saved scroll state. */
class NativeSendNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun systemBackReturnsToThePreviousTab() {
        val state = launch()
        compose
            .onNodeWithText(
                "接收",
                useUnmergedTree = true,
            ).performClick()
        compose.onNodeWithText("让分享，来到你身边。").assertIsDisplayed()
        compose
            .onNodeWithText(
                "设置",
                useUnmergedTree = true,
            ).performClick()
        compose.onNodeWithText("让 NativeSend 更适合你。").assertIsDisplayed()

        pressBack()
        compose.onNodeWithText("让分享，来到你身边。").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(
                AppTab.Receive,
                state.value.tab,
            )
        }

        pressBack()
        compose.onNodeWithText("好东西，\n即刻分享。").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(
                AppTab.Send,
                state.value.tab,
            )
        }
    }

    @Test
    fun destinationScrollPositionsStayIndependentAndAreRestoredOnBack() {
        launch(
            initial =
            AppUiState(
                selectedFiles =
                List(24) { index ->
                    SharedFile(
                        name = "navigation-scroll-$index.txt",
                        size = 256,
                        mimeType = "text/plain",
                    )
                },
            ),
        )
        compose.onNodeWithText(SEND_FOOTER).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("好东西，\n即刻分享。").assertIsNotDisplayed()

        compose
            .onNodeWithText(
                "设置",
                useUnmergedTree = true,
            ).performClick()
        compose.onNodeWithText("让 NativeSend 更适合你。").assertIsDisplayed()
        compose.onNodeWithText("关于 NativeSend").performScrollTo().assertIsDisplayed()

        pressBack()
        compose.onNodeWithText(SEND_FOOTER).assertIsDisplayed()
        compose.onNodeWithText("好东西，\n即刻分享。").assertIsNotDisplayed()

        compose
            .onNodeWithText(
                "接收",
                useUnmergedTree = true,
            ).performClick()
        compose.onNodeWithText("让分享，来到你身边。").assertIsDisplayed()
    }

    @Test
    fun pendingSendConfirmationAndPinSurviveStateRestorationAfterPeerLeaves() {
        val peer =
            Peer(
                fingerprint = "restoration-peer-fingerprint",
                alias = "恢复测试电脑",
                ip = "192.168.1.17",
                port = 54443,
                protocol = "https",
                deviceModel = "Restoration desktop",
                deviceType = "desktop",
                lastSeen = 1_735_000_123_456L,
            )
        val state =
            mutableStateOf(
                AppUiState(
                    transferState =
                    TransferState(
                        isRunning = true,
                        peers = listOf(peer),
                    ),
                    selectedFiles =
                    listOf(
                        SharedFile(
                            name = "restore.txt",
                            size = 12,
                        ),
                    ),
                ),
            )
        val actions = NavigationActions(state = state)
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            NativesendTheme(dynamicColor = false) {
                NativeSendApp(
                    state = state.value,
                    actions = actions,
                )
            }
        }
        compose.onNodeWithText(peer.alias).performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("391527")
        compose.runOnIdle {
            state.value = state.value.copy(transferState = state.value.transferState.copy(peers = emptyList()))
        }

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("发送到 ${peer.alias}").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertTextContains("391527")
        compose.onNodeWithText("开始发送").performClick()
        compose.runOnIdle {
            assertEquals(
                peer,
                actions.sentPeer,
            )
            assertEquals(
                "391527",
                actions.sentPin,
            )
            assertEquals(
                1,
                actions.sendCount,
            )
        }
    }

    private fun launch(initial: AppUiState = AppUiState()): MutableState<AppUiState> {
        val state = mutableStateOf(initial)
        val actions = NavigationActions(state = state)
        compose.setContent {
            NativesendTheme(dynamicColor = false) {
                NativeSendApp(
                    state = state.value,
                    actions = actions,
                )
            }
        }
        return state
    }

    private fun pressBack() {
        compose.waitForIdle()
        Espresso.pressBack()
        compose.waitForIdle()
    }

    private class NavigationActions(
        private val state: MutableState<AppUiState>,
    ) : AppActions {
        var sentPeer: Peer? = null
        var sentPin: String? = null
        var sendCount = 0

        override fun selectTab(tab: AppTab) {
            state.value = state.value.copy(tab = tab)
        }

        override fun pickFiles() {}

        override fun pickMedia() {}

        override fun addText(text: String) {}

        override fun removeFile(id: String) {}

        override fun clearSelection() {}

        override fun send(
            peer: Peer,
            pin: String?,
        ) {
            sentPeer = peer
            sentPin = pin
            sendCount++
        }

        override fun refresh() {}

        override fun connect(address: String) {}

        override fun respondToRequest(
            id: String,
            accept: Boolean,
        ) {}

        override fun cancelTransfer(id: String) {}

        override fun clearHistory() {}

        override fun updateAlias(alias: String) {}

        override fun updateTheme(mode: ThemeMode) {}

        override fun updateDynamicColors(enabled: Boolean) {}

        override fun updateReceiveEnabled(enabled: Boolean) {}

        override fun updateAutoSave(enabled: Boolean) {}

        override fun updateForegroundServiceEnabled(enabled: Boolean) {}

        override fun updateReceiveNotificationsEnabled(enabled: Boolean) {}

        override fun updateKeepScreenOn(enabled: Boolean) {}

        override fun chooseSaveFolder() {}

        override fun updatePort(port: Int) {}

        override fun dismissMessage() {}

        override fun openFile(
            uri: String,
            mimeType: String,
        ) {}

        override fun requestNetworkPermission() {}
    }

    private companion object {
        const val SEND_FOOTER = "局域网直连 · 无需互联网"
    }
}
