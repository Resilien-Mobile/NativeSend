package com.baidaidai.nativesend.ui.layout

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.ui.components.common.FloatingNavigationBar
import com.baidaidai.nativesend.ui.components.common.FloatingNavigationBarItem
import com.baidaidai.nativesend.ui.components.common.IncomingTransferDialog
import com.baidaidai.nativesend.ui.components.common.ReceivedCharactersDialog
import com.baidaidai.nativesend.ui.components.common.WarningDialog
import com.baidaidai.nativesend.ui.components.homeScreen.HomeScreenDialogs
import com.baidaidai.nativesend.ui.components.homeScreen.HomeScreenNecessaryComponents
import com.baidaidai.nativesend.ui.components.settingScreen.SettingScreenDialogs
import com.baidaidai.nativesend.ui.components.settingScreen.SettingScreenNecessaryComponents
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.baidaidai.nativesend.ui.navigation.`interface`.NativeSendNavigationKey
import com.baidaidai.nativesend.ui.navigation.model.HomeScreenKey
import com.baidaidai.nativesend.ui.navigation.model.SettingScreenKey
import com.baidaidai.nativesend.ui.navigation.nativeSendBackTransition
import com.baidaidai.nativesend.ui.navigation.nativeSendForwardTransition
import com.baidaidai.nativesend.ui.screens.HomeScreen
import com.baidaidai.nativesend.ui.screens.SettingScreen

// 应用布局统一管理状态、平台集成和导航。
/**
 * 统一持有导航、Scaffold 与顶栏滚动行为，主动收集两个页面的错误并承载全局确认弹窗。
 *
 * @param nativeSendHomeScreenViewModel 中控的内容、收发状态及动作来源，同时提供根布局需要消费的错误与平台事件。
 * @param nativeSendSettingScreenViewModel 设置偏好、前台服务状态及动作来源，同时提供需要根布局确认的设置与运行时错误。
 */
@Composable
fun NativeSendLayout(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel = viewModel<NativeSendHomeScreenViewModel>(),
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel = viewModel<NativeSendSettingScreenViewModel>(),
) {

    // 各页独立状态
    val homeScreenUiState by nativeSendHomeScreenViewModel.homeScreenUiState.collectAsStateWithLifecycle()
    val transferState by nativeSendHomeScreenViewModel.transferState.collectAsStateWithLifecycle()
    val settingScreenPreferences by nativeSendSettingScreenViewModel.settingScreenPreferences.collectAsStateWithLifecycle()

    // 全局收发确认与操作反馈
    val incomingRequest = transferState.incoming
    val receivedCharacters by nativeSendHomeScreenViewModel.receivedCharacters.collectAsStateWithLifecycle()
    val homeScreenMessage by nativeSendHomeScreenViewModel.homeScreenMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember {

        SnackbarHostState()

    }

    // 全局错误与确认动作
    var currentError by remember {

        mutableStateOf<NativeSendError?>(value = null)

    }
    var onErrorConfirmed by remember {

        mutableStateOf<() -> Unit>(value = {

        })

    }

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
    LaunchedEffect(key1 = nativeSendHomeScreenViewModel) {

        nativeSendHomeScreenViewModel.homeScreenError.collect { error ->

            currentError = error
            onErrorConfirmed = nativeSendHomeScreenViewModel::clearError

        }

    }
    LaunchedEffect(key1 = nativeSendSettingScreenViewModel) {

        nativeSendSettingScreenViewModel.settingScreenError.collect { error ->

            currentError = error
            onErrorConfirmed = nativeSendSettingScreenViewModel::clearError

        }

    }
    LaunchedEffect(key1 = homeScreenMessage) {

        homeScreenMessage?.let {

            snackbarHostState.showSnackbar(
                message = it,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            nativeSendHomeScreenViewModel.clearMessage()

        }

    }
    // 平台集成
    NativeSendPlatformEffects(
        nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
        nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
        appSettings = settingScreenPreferences,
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
                    isDeviceOnline = transferState.isRunning && homeScreenUiState.hasLocalNetworkPermission,
                )
                SettingScreenKey -> SettingScreenNecessaryComponents.SettingScreenTopAppBar(
                    topAppBarScrollBehavior = topAppBarScrollBehavior,
                )

            }

        },
        snackbarHost = {

            SnackbarHost(hostState = snackbarHostState)

        },
        bottomBar = {

            FloatingNavigationBar {

                bottomNavigationKeys.forEach { nativeSendNavigationKey ->

                    FloatingNavigationBarItem(
                        isSelected = currentNavigationKey == nativeSendNavigationKey,
                        label = nativeSendNavigationKey.title,
                        iconRes = nativeSendNavigationKey.iconRes,
                        onClick = {

                            if (navigationBackStack.lastOrNull() != nativeSendNavigationKey) {

                                navigationBackStack.clear()
                                navigationBackStack.add(nativeSendNavigationKey)

                            }

                        },
                    )

                }

            }

        },
    ) { contentPadding ->

        NavDisplay(
            backStack = navigationBackStack,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {

                nativeSendForwardTransition()

            },
            popTransitionSpec = {

                nativeSendBackTransition()

            },
            predictivePopTransitionSpec = {

                nativeSendBackTransition()

            },
            entryProvider = entryProvider {

                entry<HomeScreenKey> {

                    HomeScreen(
                        nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
                        contentPadding = contentPadding,
                    )

                }
                entry<SettingScreenKey> {

                    SettingScreen(
                        nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
                        contentPadding = contentPadding,
                    )

                }

            },
        )

    }

    // 有时限的接收请求优先，已收集错误保留到审批后确认
    val error = currentError
    val currentReceivedCharacters = receivedCharacters
    if (incomingRequest != null) {

        IncomingTransferDialog(
            incomingRequest = incomingRequest,
            homeScreenActions = nativeSendHomeScreenViewModel,
        )

    } else if (error != null) {

        WarningDialog(
            error = error,
            onDismiss = onErrorConfirmed,
        )

    } else if (currentReceivedCharacters != null) {

        ReceivedCharactersDialog(
            receivedCharacters = currentReceivedCharacters,
            homeScreenActions = nativeSendHomeScreenViewModel,
        )

    } else {

        when (currentNavigationKey) {

            HomeScreenKey -> HomeScreenDialogs(
                nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
            )
            SettingScreenKey -> SettingScreenDialogs(
                nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
            )

        }

    }

}
