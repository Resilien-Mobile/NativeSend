package com.baidaidai.nativesend.ui.layout

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiEffect
import com.baidaidai.nativesend.ui.uistate.SettingScreenUiEffect
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk

// 管理根布局的系统回调、权限请求和窗口状态。
@Composable
fun NativeSendPlatformEffects(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    appSettings: AppSettings,
) {
    // 宿主环境
    val hostActivity = requireNotNull(LocalActivity.current)
    val hostWindow = hostActivity.window
    val shouldUseDarkSystemBarIcons = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    // 权限请求状态
    var hasRequestedNetworkPermission by rememberSaveable { mutableStateOf(value = false) }
    var isEnablingForegroundService by rememberSaveable { mutableStateOf(value = false) }
    var hasRequestedReceiveNotificationPermission by rememberSaveable { mutableStateOf(value = false) }

    // 系统结果回调
    val notificationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        nativeSendSettingScreenViewModel.enableReceiveNotificationsAfterPermission()
    }

    val filePickerLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            nativeSendHomeScreenViewModel.resolveSharedUris(
                sharedUris = uris.map(Uri::toString),
            )
        }
    val mediaPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickMultipleVisualMedia(100),
        ) { uris ->
            nativeSendHomeScreenViewModel.resolveSharedUris(
                sharedUris = uris.map(Uri::toString),
            )
        }
    val directoryPickerLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let {
                catchingResult(
                    mapError = { error ->
                        SettingError(
                            title = "保存位置不可用",
                            message = "无法获得文件夹访问权限，请重新选择",
                            cause = error,
                        )
                    },
                ) {
                    hostActivity.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }.onOk { nativeSendSettingScreenViewModel.syncSaveDirectory(uri = uri.toString()) }
                    .onErr { error ->
                        nativeSendSettingScreenViewModel.reportError(error = error)
                    }
            }
        }
    val networkAndServicePermissionLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestMultiplePermissions()) {
            nativeSendHomeScreenViewModel.syncNetworkPermission(isGranted = hasNetworkPermission(hostActivity = hostActivity))
            if (isEnablingForegroundService) {
                isEnablingForegroundService = false
                nativeSendSettingScreenViewModel.enableForegroundServiceAfterPermission()
            }
        }
    val receiveNotificationPermissionLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                nativeSendSettingScreenViewModel.canPostReceiveNotifications().onOk { canPostNotifications ->
                    if (canPostNotifications) {
                        nativeSendSettingScreenViewModel.enableReceiveNotificationsAfterPermission()
                    } else {
                        openReceiveNotificationSettings(
                            hostActivity = hostActivity,
                            nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
                            notificationSettingsLauncher = notificationSettingsLauncher,
                        )
                    }
                }
            } else {
                nativeSendSettingScreenViewModel.showError(
                    title = "通知权限未开启",
                    message = "通知权限未开启，接收完成通知保持关闭",
                )
            }
        }

    // 页面生命周期
    LifecycleEventEffect(event = Lifecycle.Event.ON_RESUME) {
        nativeSendHomeScreenViewModel.syncNetworkPermission(isGranted = hasNetworkPermission(hostActivity = hostActivity))
    }
    LifecycleStartEffect(key1 = nativeSendHomeScreenViewModel) {
        nativeSendHomeScreenViewModel.syncUiVisibility(isVisible = true)
        onStopOrDispose {
            if (!hostActivity.isChangingConfigurations) {
                nativeSendHomeScreenViewModel.syncUiVisibility(isVisible = false)
            }
        }
    }

    // 权限申请与界面事件
    LaunchedEffect(key1 = nativeSendHomeScreenViewModel) {
        catchingResult(
            mapError = { error ->
                RuntimeError(
                    title = "本地网络授权失败",
                    message = "无法申请本地网络权限：${error.localizedMessage ?: "请在系统设置中检查权限"}",
                    cause = error,
                )
            },
        ) {
            if (hasNetworkPermission(hostActivity = hostActivity)) {
                nativeSendHomeScreenViewModel.syncNetworkPermission(isGranted = true)
            }
            val missing =
                buildList {
                    if (!hasNetworkPermission(hostActivity = hostActivity)) add(LOCAL_NETWORK_PERMISSION)
                }
            if (missing.isNotEmpty() && !hasRequestedNetworkPermission) {
                networkAndServicePermissionLauncher.launch(missing.toTypedArray())
                if (LOCAL_NETWORK_PERMISSION in missing) hasRequestedNetworkPermission = true
            }
        }.onErr { error ->
            nativeSendHomeScreenViewModel.reportError(error = error)
        }
        nativeSendHomeScreenViewModel.uiEffects.collect { uiEffect ->
            catchingResult(
                mapError = { error ->
                    when (uiEffect) {
                        HomeScreenUiEffect.PickFiles -> {
                            FileError(
                                title = "无法选择文件",
                                message = error.localizedMessage ?: "无法打开文件选择器，请检查系统文件管理器",
                                cause = error,
                            )
                        }
                        HomeScreenUiEffect.PickMedia -> {
                            FileError(
                                title = "无法选择照片",
                                message = error.localizedMessage ?: "无法打开照片选择器，请检查系统媒体应用",
                                cause = error,
                            )
                        }
                        HomeScreenUiEffect.RequestNetworkPermission -> {
                            RuntimeError(
                                title = "本地网络授权失败",
                                message = error.localizedMessage ?: "无法申请本地网络权限，请在系统设置中检查权限",
                                cause = error,
                            )
                        }
                    }
                },
            ) {
                when (uiEffect) {
                    HomeScreenUiEffect.PickFiles -> {
                        filePickerLauncher.launch(arrayOf("*/*"))
                    }
                    HomeScreenUiEffect.PickMedia -> {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(
                                mediaType = ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                            ),
                        )
                    }
                    HomeScreenUiEffect.RequestNetworkPermission -> {
                        if (Build.VERSION.SDK_INT >= 37) {
                            if (hasRequestedNetworkPermission &&
                                !hostActivity.shouldShowRequestPermissionRationale(LOCAL_NETWORK_PERMISSION) &&
                                !hasNetworkPermission(hostActivity = hostActivity)
                            ) {
                                hostActivity.startActivity(
                                    Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        "package:${hostActivity.packageName}".toUri(),
                                    ),
                                )
                            } else {
                                networkAndServicePermissionLauncher.launch(arrayOf(LOCAL_NETWORK_PERMISSION))
                                hasRequestedNetworkPermission = true
                            }
                        } else {
                            nativeSendHomeScreenViewModel.syncNetworkPermission(isGranted = true)
                        }
                    }
                }
            }.onErr { error ->
                nativeSendHomeScreenViewModel.reportError(error = error)
            }
        }
    }

    // 设置授权与目录选择
    LaunchedEffect(key1 = nativeSendSettingScreenViewModel) {
        nativeSendSettingScreenViewModel.uiEffects.collect { uiEffect ->
            catchingResult(
                mapError = { error ->
                    SettingError(
                        title = "设置操作失败",
                        message = error.localizedMessage ?: "无法完成设置操作，请检查系统权限和应用",
                        cause = error,
                    )
                },
            ) {
                when (uiEffect) {
                    SettingScreenUiEffect.PickDirectory -> {
                        directoryPickerLauncher.launch(null)
                    }
                    SettingScreenUiEffect.EnableForegroundService -> {
                        val servicePermissions =
                            buildList {
                                if (!hasNetworkPermission(hostActivity = hostActivity)) add(LOCAL_NETWORK_PERMISSION)
                                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                        hostActivity,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        if (servicePermissions.isEmpty()) {
                            nativeSendSettingScreenViewModel.enableForegroundServiceAfterPermission()
                        } else {
                            isEnablingForegroundService = true
                            networkAndServicePermissionLauncher.launch(servicePermissions.toTypedArray())
                            if (LOCAL_NETWORK_PERMISSION in servicePermissions) hasRequestedNetworkPermission = true
                        }
                    }
                    SettingScreenUiEffect.EnableReceiveNotifications -> {
                        val needsPermission =
                            Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                hostActivity,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) != PackageManager.PERMISSION_GRANTED
                        if (needsPermission) {
                            if (hasRequestedReceiveNotificationPermission &&
                                !hostActivity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                            ) {
                                openReceiveNotificationSettings(
                                    hostActivity = hostActivity,
                                    nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
                                    notificationSettingsLauncher = notificationSettingsLauncher,
                                )
                            } else {
                                receiveNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                hasRequestedReceiveNotificationPermission = true
                            }
                        } else {
                            nativeSendSettingScreenViewModel.canPostReceiveNotifications().onOk { canPostNotifications ->
                                if (canPostNotifications) {
                                    nativeSendSettingScreenViewModel.enableReceiveNotificationsAfterPermission()
                                } else {
                                    openReceiveNotificationSettings(
                                        hostActivity = hostActivity,
                                        nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
                                        notificationSettingsLauncher = notificationSettingsLauncher,
                                    )
                                }
                            }
                        }
                    }
                }
            }.onErr { error ->
                if (uiEffect == SettingScreenUiEffect.EnableForegroundService) isEnablingForegroundService = false
                nativeSendSettingScreenViewModel.reportError(error = error)
            }
        }
    }

    // 窗口状态
    DisposableEffect(
        key1 = appSettings.isKeepScreenOnEnabled,
        key2 = hostWindow,
    ) {
        if (appSettings.isKeepScreenOnEnabled) {
            hostWindow.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            hostWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { hostWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    SideEffect {
        WindowCompat
            .getInsetsController(
                hostWindow,
                hostWindow.decorView,
            ).apply {
                isAppearanceLightStatusBars = shouldUseDarkSystemBarIcons
                isAppearanceLightNavigationBars = shouldUseDarkSystemBarIcons
            }
    }
}

// 通知设置
private fun openReceiveNotificationSettings(
    hostActivity: Activity,
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    notificationSettingsLauncher: ActivityResultLauncher<Intent>,
) {
    catchingResult(
        mapError = { error ->
            SettingError(
                title = "无法打开通知设置",
                message = "无法打开通知设置，请在系统设置中允许 NativeSend 通知",
                cause = error,
            )
        },
    ) {
        val notificationSettingsIntent =
            if (!NotificationManagerCompat.from(hostActivity).areNotificationsEnabled() ||
                (
                    Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        hostActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                    )
            ) {
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                    android.provider.Settings.EXTRA_APP_PACKAGE,
                    hostActivity.packageName,
                )
            } else {
                Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(
                        android.provider.Settings.EXTRA_APP_PACKAGE,
                        hostActivity.packageName,
                    ).putExtra(
                        android.provider.Settings.EXTRA_CHANNEL_ID,
                        NotificationGateway.RECEIVE_CHANNEL_ID,
                    )
            }
        notificationSettingsLauncher.launch(notificationSettingsIntent)
    }.onErr { error ->
        nativeSendSettingScreenViewModel.reportError(error = error)
    }
}

// 本地网络权限
private fun hasNetworkPermission(hostActivity: Activity): Boolean =
    Build.VERSION.SDK_INT < 37 ||
        ContextCompat.checkSelfPermission(
            hostActivity,
            LOCAL_NETWORK_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED

private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
