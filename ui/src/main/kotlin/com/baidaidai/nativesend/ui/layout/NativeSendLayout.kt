package com.baidaidai.nativesend.ui.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.baidaidai.nativesend.domain.peer.model.Peer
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
import com.baidaidai.nativesend.ui.screens.HistoryScreen
import com.baidaidai.nativesend.ui.screens.ReceiveScreen
import com.baidaidai.nativesend.ui.screens.SendScreen
import com.baidaidai.nativesend.ui.screens.SettingScreen
import com.baidaidai.nativesend.ui.uistate.AppTab
import com.baidaidai.nativesend.ui.uistate.PeerStateSaver

// 应用布局统一管理状态、平台集成和导航。
@Composable
fun NativeSendLayout(
    nativeSendViewModel: NativeSendViewModel = viewModel<NativeSendViewModel>(),
) {
    // 界面状态与操作
    val appUiState by nativeSendViewModel.appUiState.collectAsStateWithLifecycle()

    // 页面交互状态
    val snackbarHostState = remember { SnackbarHostState() }
    var activeDialog by rememberSaveable { mutableStateOf<String?>(value = null) }
    var selectedSendPeer by rememberSaveable(stateSaver = PeerStateSaver) { mutableStateOf<Peer?>(value = null) }

    // 导航状态
    val navigationBackStack = rememberNavBackStack(appUiState.tab.toNavigationKey())
    val currentDestinationKey = navigationBackStack.lastOrNull() as? NativeSendNavigationKey ?: SendScreenKey
    val selectedAppTab = currentDestinationKey.toAppTab()

    // 导航操作
    fun navigateTo(
        appTab: AppTab,
    ) {
        val targetDestinationKey = appTab.toNavigationKey()
        if (navigationBackStack.lastOrNull() != targetDestinationKey) {
            navigationBackStack.add(targetDestinationKey)
        }
        nativeSendViewModel.selectTab(appTab = appTab)
    }

    fun navigateBack() {
        if (navigationBackStack.size > 1) {
            navigationBackStack.removeLastOrNull()
            val previousDestinationKey = navigationBackStack.lastOrNull() as? NativeSendNavigationKey ?: SendScreenKey
            nativeSendViewModel.selectTab(appTab = previousDestinationKey.toAppTab())
        }
    }

    // 页面副作用
    LaunchedEffect(key1 = appUiState.tab) {
        val requestedDestinationKey = appUiState.tab.toNavigationKey()
        if (navigationBackStack.lastOrNull() != requestedDestinationKey) {
            navigationBackStack.add(requestedDestinationKey)
        }
    }
    LaunchedEffect(key1 = appUiState.message) {
        appUiState.message?.let {
            snackbarHostState.showSnackbar(
                message = it,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            nativeSendViewModel.dismissMessage()
        }
    }
    // 平台集成
    NativeSendPlatformEffects(
        nativeSendViewModel = nativeSendViewModel,
        appSettings = appUiState.appSettings,
    )

    // 布局渲染
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                AppTab.entries.forEach { appTab ->
                    NavigationBarItem(
                        selected = selectedAppTab == appTab,
                        onClick = { navigateTo(appTab = appTab) },
                        icon = {
                            Icon(
                                imageVector = appTab.icon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(text = appTab.title) },
                    )
                }
            }
        },
    ) { contentPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(paddingValues = contentPadding)) {
            NavDisplay(
                backStack = navigationBackStack,
                onBack = ::navigateBack,
                transitionSpec = { nativeSendForwardTransition() },
                popTransitionSpec = { nativeSendBackTransition() },
                predictivePopTransitionSpec = { nativeSendBackTransition() },
                entryProvider = entryProvider {
                    entry<SendScreenKey> {
                        SendScreen(
                            appUiState = appUiState,
                            appActions = nativeSendViewModel,
                            showDialog = { activeDialog = it },
                            selectPeer = { selectedSendPeer = it },
                        )
                    }
                    entry<ReceiveScreenKey> {
                        ReceiveScreen(
                            appUiState = appUiState,
                            appActions = nativeSendViewModel,
                        )
                    }
                    entry<HistoryScreenKey> {
                        HistoryScreen(
                            appUiState = appUiState,
                            appActions = nativeSendViewModel,
                            clear = { activeDialog = "clearHistory" },
                        )
                    }
                    entry<SettingScreenKey> {
                        SettingScreen(
                            appUiState = appUiState,
                            appActions = nativeSendViewModel,
                            showDialog = { activeDialog = it },
                        )
                    }
                },
            )
        }
    }

    /**
     * 暂时忽略
     */
    NativeSendDialogs(
        appUiState = appUiState,
        appActions = nativeSendViewModel,
        dialog = activeDialog,
        onDialogChange = { activeDialog = it },
        sendPeer = selectedSendPeer,
        onSendPeerChange = { selectedSendPeer = it },
    )
}
