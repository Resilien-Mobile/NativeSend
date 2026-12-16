package com.baidaidai.nativesend.ui.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.ui.components.common.NativeSendDialogs
import com.baidaidai.nativesend.ui.components.homeScreen.HomeScreenNecessaryComponents
import com.baidaidai.nativesend.ui.components.settingScreen.SettingScreenNecessaryComponents
import com.baidaidai.nativesend.ui.model.NativeSendViewModel
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import com.baidaidai.nativesend.ui.navigation.model.HomeScreenKey
import com.baidaidai.nativesend.ui.navigation.model.SettingScreenKey
import com.baidaidai.nativesend.ui.navigation.nativeSendBackTransition
import com.baidaidai.nativesend.ui.navigation.nativeSendForwardTransition
import com.baidaidai.nativesend.ui.screens.HomeScreen
import com.baidaidai.nativesend.ui.screens.SettingScreen
import com.baidaidai.nativesend.ui.uistate.PeerStateSaver

// 应用布局统一管理状态、平台集成和导航。
@OptIn(ExperimentalMaterial3Api::class)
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
    val navigationBackStack = rememberNavBackStack(HomeScreenKey)
    val currentNavigationKey = navigationBackStack.lastOrNull()
    val bottomNavigationKeys = listOf(
        HomeScreenKey,
        SettingScreenKey,
    )

    // 顶部栏滚动
    val topAppBarScrollBehavior = key(currentNavigationKey) {
        TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    }

    // 页面副作用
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
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(
                connection = topAppBarScrollBehavior.nestedScrollConnection,
            ),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            when (currentNavigationKey) {
                HomeScreenKey -> HomeScreenNecessaryComponents.HomeScreenTopAppBar(
                    topAppBarScrollBehavior = topAppBarScrollBehavior,
                    isDeviceOnline = appUiState.transferState.isRunning && appUiState.hasNetworkPermission,
                )
                SettingScreenKey -> SettingScreenNecessaryComponents.SettingScreenTopAppBar(
                    topAppBarScrollBehavior = topAppBarScrollBehavior,
                )
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                bottomNavigationKeys.forEach { nativeSendNavigationKey ->
                    NavigationBarItem(
                        selected = currentNavigationKey == nativeSendNavigationKey,
                        onClick = {
                            if (navigationBackStack.lastOrNull() != nativeSendNavigationKey) {
                                navigationBackStack.clear()
                                navigationBackStack.add(nativeSendNavigationKey)
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = nativeSendNavigationKey.icon,
                                contentDescription = null,
                            )
                        },
                        label = { Text(text = nativeSendNavigationKey.title) },
                    )
                }
            }
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues = contentPadding)
        ) {
            NavDisplay(
                backStack = navigationBackStack,
                transitionSpec = { nativeSendForwardTransition() },
                popTransitionSpec = { nativeSendBackTransition() },
                predictivePopTransitionSpec = { nativeSendBackTransition() },
                entryProvider = entryProvider {
                    entry<HomeScreenKey> {
                        HomeScreen(
                            appUiState = appUiState,
                            appActions = nativeSendViewModel,
                            showDialog = { activeDialog = it },
                            selectPeer = { selectedSendPeer = it },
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
