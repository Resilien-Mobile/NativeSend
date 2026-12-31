package com.baidaidai.nativesend.ui.layout

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.ui.component.common.FloatingNavigationBar
import com.baidaidai.nativesend.ui.component.common.FloatingNavigationBarItem
import com.baidaidai.nativesend.ui.component.common.ReceivedCharactersDialog
import com.baidaidai.nativesend.ui.component.common.TransferBottomSheet
import com.baidaidai.nativesend.ui.component.common.TransferConfirmationButtons
import com.baidaidai.nativesend.ui.component.common.WarningDialog
import com.baidaidai.nativesend.ui.component.diagnosticLog.DiagnosticLogTopAppBar
import com.baidaidai.nativesend.ui.component.homeScreen.HomeScreenDialogs
import com.baidaidai.nativesend.ui.component.homeScreen.HomeScreenTopAppBar
import com.baidaidai.nativesend.ui.component.homeScreen.ReceiveConfirmationContent
import com.baidaidai.nativesend.ui.component.settingScreen.SettingScreenDialogs
import com.baidaidai.nativesend.ui.component.settingScreen.SettingScreenTopAppBar
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.baidaidai.nativesend.ui.navigation.model.DiagnosticLogScreenKey
import com.baidaidai.nativesend.ui.navigation.model.HomeScreenKey
import com.baidaidai.nativesend.ui.navigation.model.SettingScreenKey
import com.baidaidai.nativesend.ui.navigation.nativeSendBackTransition
import com.baidaidai.nativesend.ui.navigation.nativeSendForwardTransition
import com.baidaidai.nativesend.ui.screen.DiagnosticLogScreen
import com.baidaidai.nativesend.ui.screen.HomeScreen
import com.baidaidai.nativesend.ui.screen.SettingScreen
import com.baidaidai.nativesend.ui.uistate.HomeScreenDialog
import com.baidaidai.nativesend.ui.uistate.TransferSheetState

/**
 * 统一持有导航、Scaffold 与顶栏滚动行为，主动收集两个页面的错误并承载全局确认弹窗。
 *
 * @param nativeSendHomeScreenViewModel 宿主传入的中控实例，外部分享入口、根布局与中控页共享。
 * @param nativeSendSettingScreenViewModel 设置偏好、前台服务状态及动作来源，同时提供需要根布局确认的设置与运行时错误。
 */
@Composable
fun NativeSendLayout(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel = viewModel(),
) {

    // 各页独立状态
    val hasLocalNetworkPermission by nativeSendHomeScreenViewModel.hasLocalNetworkPermission
        .collectAsStateWithLifecycle()
    val settingScreenPreferences by nativeSendSettingScreenViewModel.settingScreenPreferences
        .collectAsStateWithLifecycle()

    // 传输进度由中控展示，根布局只在监听状态或待审批请求变化时更新。
    val transferState = nativeSendHomeScreenViewModel.transferState
        .collectAsStateWithLifecycle()
    val isCoreRestarting by nativeSendHomeScreenViewModel.isCoreRestarting
        .collectAsStateWithLifecycle()
    val isListening by remember(transferState) {

        derivedStateOf { transferState.value.isRunning }

    }
    val pendingRequest by remember(transferState) {

        derivedStateOf { transferState.value.incoming }

    }

    // 面板位置只在绘制阶段读取，拖动不触发整页重组。
    val sendSheetState by nativeSendHomeScreenViewModel.sendSheetState
        .collectAsStateWithLifecycle()
    val receiveSheetState by nativeSendHomeScreenViewModel.receiveSheetState
        .collectAsStateWithLifecycle()
    val approvalSheet = remember(pendingRequest) {

        pendingRequest?.let { request ->

            TransferSheetState(
                incomingRequest = request,
                isTransferring = false,
            )

        }

    }
    var transferSheetExpansion by remember { mutableFloatStateOf(value = 0f) }

    // 全局收发确认与操作反馈
    val receivedCharacters by nativeSendHomeScreenViewModel.receivedCharacters
        .collectAsStateWithLifecycle()
    val homeScreenMessage by nativeSendHomeScreenViewModel.homeScreenMessage
        .collectAsStateWithLifecycle()
    val snackbarHostState = remember {

        SnackbarHostState()

    }

    // 两个来源单独保留，任一页面重放的 null 都不能清除另一个页面待确认的错误。
    var homeScreenError by remember(nativeSendHomeScreenViewModel) {

        mutableStateOf<NativeSendError?>(value = null)

    }
    var settingScreenError by remember(nativeSendSettingScreenViewModel) {

        mutableStateOf<NativeSendError?>(value = null)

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

            homeScreenError = error

        }

    }
    LaunchedEffect(key1 = nativeSendSettingScreenViewModel) {

        nativeSendSettingScreenViewModel.settingScreenError.collect { error ->

            settingScreenError = error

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

    // 系统配色变化时刷新色板，普通的页面重组复用当前色板。
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isDarkTheme = isSystemInDarkTheme()
    val isDynamicColorEnabled = settingScreenPreferences?.isDynamicColorEnabled == true
    val colorScheme = remember(context, configuration, isDarkTheme, isDynamicColorEnabled) {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isDynamicColorEnabled) {

            if (isDarkTheme) dynamicDarkColorScheme(context = context) else dynamicLightColorScheme(context = context)

        } else {

            if (isDarkTheme) darkColorScheme() else lightColorScheme()

        }

    }
    MaterialTheme(colorScheme = colorScheme) {

        // 平台集成
        NativeSendPlatformEffects(
            nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
            nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
            isKeepScreenOnEnabled = settingScreenPreferences?.isKeepScreenOnEnabled == true,
        )

        // 限时审批优先。错误和已保存的文本暂时让其他面板退场，不丢失正在运行的批次。
        val incomingRequest = pendingRequest
        val pendingHomeError = homeScreenError
        val pendingSettingError = settingScreenError
        val currentReceivedCharacters = receivedCharacters
        val loadedSettings = settingScreenPreferences
        val currentSheet = when {

            approvalSheet != null -> {

                approvalSheet

            }
            pendingHomeError != null || pendingSettingError != null || currentReceivedCharacters != null -> {

                null

            }
            else -> {

                receiveSheetState ?: sendSheetState

            }

        }

        // 只处理面板背后的主界面，面板和其他弹窗始终清晰。
        val backdrop = if (currentSheet == null) {

            Modifier

        } else {

            Modifier.transferSheetBackdrop(
                scrimColor = MaterialTheme.colorScheme.scrim,
                expansion = { transferSheetExpansion },
            )

        }

        // 布局渲染
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .then(other = backdrop)
                .nestedScroll(
                    connection = topAppBarScrollBehavior.nestedScrollConnection,
                ),
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {

                when (currentNavigationKey) {

                    HomeScreenKey -> HomeScreenTopAppBar(
                        topAppBarScrollBehavior = topAppBarScrollBehavior,
                        isCoreRunning = isListening && hasLocalNetworkPermission,
                        isCoreRestarting = isCoreRestarting,
                        onRequestCoreRestart = {

                            nativeSendHomeScreenViewModel.showDialog(dialog = HomeScreenDialog.RestartCore)

                        },
                    )
                    SettingScreenKey -> SettingScreenTopAppBar(
                        topAppBarScrollBehavior = topAppBarScrollBehavior,
                    )
                    DiagnosticLogScreenKey -> DiagnosticLogTopAppBar(
                        topAppBarScrollBehavior = topAppBarScrollBehavior,
                        onBack = {

                            if (navigationBackStack.lastOrNull() == DiagnosticLogScreenKey) {

                                navigationBackStack.removeAt(index = navigationBackStack.lastIndex)

                            }

                        },
                    )

                }

            },
            snackbarHost = {

                SnackbarHost(hostState = snackbarHostState)

            },
            bottomBar = {

                if (currentNavigationKey in bottomNavigationKeys) {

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
                            onShowDiagnosticLog = {

                                if (navigationBackStack.lastOrNull() == SettingScreenKey) {

                                    navigationBackStack.add(DiagnosticLogScreenKey)

                                }

                            },
                            contentPadding = contentPadding,
                        )

                    }
                    entry<DiagnosticLogScreenKey> {

                        DiagnosticLogScreen(
                            diagnosticLogViewModel = viewModel(),
                            snackbarHostState = snackbarHostState,
                            contentPadding = contentPadding,
                        )

                    }

                },
            )

        }

        // 同一接收批次从审批过渡到进度时保留面板位置，不沿用上一批的滚动与计时。
        when {

            currentSheet != null -> {

                val isReceiving = currentSheet.direction == Direction.Receive
                val sessionId = currentSheet.sessionId
                val transferRecords by remember(sessionId, currentSheet.direction, transferState) {

                    derivedStateOf {

                        if (sessionId == null) emptyList()
                        else transferState.value.transfers.filter { record ->

                            record.direction == currentSheet.direction && record.sessionId == sessionId

                        }

                    }

                }
                key(currentSheet.direction, sessionId.takeIf { isReceiving }) {

                    TransferBottomSheet(
                        transferSheetState = currentSheet,
                        transferRecords = transferRecords,
                        onCancelTransfer = {

                            nativeSendHomeScreenViewModel.cancelSheetTransfer(transferSheet = currentSheet)

                        },
                        onDismiss = {

                            nativeSendHomeScreenViewModel.clearTransferSheet(transferSheet = currentSheet)

                        },
                        onExpansionChanged = { transferSheetExpansion = it },
                    ) { closeSheet, hideBeforeReject ->

                        if (isReceiving && incomingRequest != null) {

                            ReceiveConfirmationContent(
                                incomingRequest = incomingRequest,
                                hideBeforeReject = hideBeforeReject,
                                onRespondToRequest = nativeSendHomeScreenViewModel::respondToRequest,
                                onCopyIncomingCharacters = nativeSendHomeScreenViewModel::copyIncomingCharacters,
                            )

                        } else if (!isReceiving) {

                            TransferConfirmationButtons(
                                secondaryLabel = "取消",
                                primaryLabel = "开始发送",
                                onSecondaryClick = closeSheet,
                                onPrimaryClick = nativeSendHomeScreenViewModel::sendSelectedFiles,
                            )

                        }

                    }

                }

            }
            pendingHomeError != null -> {

                WarningDialog(
                    error = pendingHomeError,
                    onDismiss = nativeSendHomeScreenViewModel::clearError,
                )

            }
            pendingSettingError != null -> {

                WarningDialog(
                    error = pendingSettingError,
                    onDismiss = nativeSendSettingScreenViewModel::clearError,
                )

            }
            currentReceivedCharacters != null -> {

                ReceivedCharactersDialog(
                    receivedCharacters = currentReceivedCharacters,
                    onCopyReceivedCharacters = nativeSendHomeScreenViewModel::copyReceivedCharacters,
                    onOpenReceivedUri = nativeSendHomeScreenViewModel::openReceivedUri,
                    onClearReceivedCharacters = nativeSendHomeScreenViewModel::clearReceivedCharacters,
                )

            }
            currentNavigationKey == HomeScreenKey -> {

                val activeDialog by nativeSendHomeScreenViewModel.activeDialog
                    .collectAsStateWithLifecycle()
                HomeScreenDialogs(
                    activeDialog = activeDialog,
                    onAddCharacters = nativeSendHomeScreenViewModel::addCharacters,
                    onConnectPeerByAddress = nativeSendHomeScreenViewModel::connectPeerByAddress,
                    onRestartCore = nativeSendHomeScreenViewModel::restartTransferCore,
                    onDismiss = nativeSendHomeScreenViewModel::dismissDialog,
                )

            }
            currentNavigationKey == SettingScreenKey && loadedSettings != null -> {

                val activeDialog by nativeSendSettingScreenViewModel.activeDialog
                    .collectAsStateWithLifecycle()
                SettingScreenDialogs(
                    activeDialog = activeDialog,
                    appSettings = loadedSettings,
                    onUpdateAlias = nativeSendSettingScreenViewModel::updateAlias,
                    onUpdatePort = nativeSendSettingScreenViewModel::updatePort,
                    onDismiss = nativeSendSettingScreenViewModel::dismissDialog,
                )

            }

        }

    }

}
