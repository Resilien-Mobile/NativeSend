package com.baidaidai.nativesend.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.ui.components.common.BrandMark
import com.baidaidai.nativesend.ui.components.common.NativeSendDialogs
import com.baidaidai.nativesend.ui.model.NativeSendViewModel
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import com.baidaidai.nativesend.ui.navigation.model.HistoryScreenKey
import com.baidaidai.nativesend.ui.navigation.model.ReceiveScreenKey
import com.baidaidai.nativesend.ui.navigation.model.SendScreenKey
import com.baidaidai.nativesend.ui.navigation.model.SettingScreenKey
import com.baidaidai.nativesend.ui.navigation.model.icon
import com.baidaidai.nativesend.ui.navigation.model.title
import com.baidaidai.nativesend.ui.navigation.model.toAppTab
import com.baidaidai.nativesend.ui.navigation.model.toNavigationKey
import com.baidaidai.nativesend.ui.navigation.nativeSendBackTransition
import com.baidaidai.nativesend.ui.navigation.nativeSendForwardTransition
import com.baidaidai.nativesend.ui.uistate.AppActions
import com.baidaidai.nativesend.ui.uistate.AppTab
import com.baidaidai.nativesend.ui.uistate.AppUiState
import com.baidaidai.nativesend.ui.uistate.PeerStateSaver

/** Production route: Hilt supplies presentation dependencies, while the Activity consumes platform effects. */
@Composable
fun NativeSendNavigationScaffold(viewModel: NativeSendViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    NativeSendApp(
        state = state,
        actions = viewModel,
    )
}

/** Pure rendering entry retained for previews and interaction tests without a running server. */
@Composable
fun NativeSendApp(
    state: AppUiState,
    actions: AppActions,
) {
    val snackbar = remember { SnackbarHostState() }
    var dialog by rememberSaveable { mutableStateOf<String?>(value = null) }
    var sendPeer by rememberSaveable(stateSaver = PeerStateSaver) { mutableStateOf<Peer?>(value = null) }
    val backStack = rememberNavBackStack(state.tab.toNavigationKey())
    val destination = backStack.lastOrNull() as? NativeSendNavigationKey ?: SendScreenKey
    val currentTab = destination.toAppTab()

    fun navigateTo(tab: AppTab) {
        val target = tab.toNavigationKey()
        if (backStack.lastOrNull() != target) backStack.add(target)
        actions.selectTab(tab = tab)
    }

    fun navigateBack() {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
            val previous = backStack.lastOrNull() as? NativeSendNavigationKey ?: SendScreenKey
            actions.selectTab(tab = previous.toAppTab())
        }
    }

    // External shares and completion notification taps can request a different root destination.
    LaunchedEffect(key1 = state.tab) {
        val requested = state.tab.toNavigationKey()
        if (backStack.lastOrNull() != requested) backStack.add(requested)
    }
    LaunchedEffect(key1 = state.message) {
        state.message?.let {
            snackbar.showSnackbar(
                message = it,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            actions.dismissMessage()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        Row(modifier = Modifier.fillMaxSize()) {
            if (isExpanded) {
                NavigationRail(
                    modifier = Modifier.fillMaxHeight(),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    header = {
                        BrandMark(
                            modifier = Modifier.padding(
                                top = 20.dp,
                                bottom = 24.dp,
                            ).size(size = 44.dp),
                        )
                    },
                ) {
                    AppTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = currentTab == tab,
                            onClick = { navigateTo(tab = tab) },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.title,
                                )
                            },
                            label = { Text(text = tab.title) },
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(weight = 1f),
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbar) },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            AppTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { navigateTo(tab = tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                        )
                                    },
                                    label = { Text(text = tab.title) },
                                )
                            }
                        }
                    }
                },
            ) { contentPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(paddingValues = contentPadding)) {
                    NavDisplay(
                        backStack = backStack,
                        onBack = ::navigateBack,
                        transitionSpec = { nativeSendForwardTransition() },
                        popTransitionSpec = { nativeSendBackTransition() },
                        predictivePopTransitionSpec = { nativeSendBackTransition() },
                        entryProvider = entryProvider {
                            entry<SendScreenKey> {
                                SendScreen(
                                    state = state,
                                    actions = actions,
                                    showDialog = { dialog = it },
                                    selectPeer = { sendPeer = it },
                                    isExpanded = isExpanded,
                                )
                            }
                            entry<ReceiveScreenKey> {
                                ReceiveScreen(
                                    state = state,
                                    actions = actions,
                                    isExpanded = isExpanded,
                                )
                            }
                            entry<HistoryScreenKey> {
                                HistoryScreen(
                                    state = state,
                                    actions = actions,
                                    clear = { dialog = "clearHistory" },
                                    isExpanded = isExpanded,
                                )
                            }
                            entry<SettingScreenKey> {
                                SettingScreen(
                                    state = state,
                                    actions = actions,
                                    showDialog = { dialog = it },
                                    isExpanded = isExpanded,
                                )
                            }
                        },
                    )
                }
            }
        }
    }
    NativeSendDialogs(
        state = state,
        actions = actions,
        dialog = dialog,
        onDialogChange = { dialog = it },
        sendPeer = sendPeer,
        onSendPeerChange = { sendPeer = it },
    )
}
