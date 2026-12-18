package com.baidaidai.nativesend.ui.layout

import android.Manifest
import android.app.Activity
import android.content.Intent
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
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.notification.gateway.RECEIVE_NOTIFICATION_CHANNEL_ID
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
/**
 * 注册系统结果回调、授权请求与窗口副作用，把页面一次性事件连接到 Android 平台 API。
 *
 * @param nativeSendHomeScreenViewModel 提供文件、媒体与网络授权事件，并接收系统结果、页面可见性及中控平台错误。
 * @param nativeSendSettingScreenViewModel 提供目录、服务与通知授权事件，并接收目录授权结果和设置平台错误。
 * @param appSettings 当前持久化偏好，使用其中的常亮开关同步宿主窗口标记。
 */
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

    // 用户主动请求的接收文字与链接系统操作
    ReceivedCharactersPlatformEffects(
        nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
        hostActivity = hostActivity,
    )

    // 最近任务卡片显示与实际持久化偏好同步
    NativeSendTaskVisibilityEffects(
        nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
        hostActivity = hostActivity,
    )

    // 权限请求状态
    var hasRequestedNetworkPermission by rememberSaveable {

        mutableStateOf(value = false)

    }
    var isEnablingForegroundService by rememberSaveable {

        mutableStateOf(value = false)

    }
    var hasRequestedReceiveNotificationPermission by rememberSaveable {

        mutableStateOf(value = false)

    }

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

                }
                    .onOk {

                        nativeSendSettingScreenViewModel.syncReceiveDirectory(directoryUri = uri.toString())

                    }
                    .onErr { error ->

                        nativeSendSettingScreenViewModel.reportError(error = error)

                    }

            }

        }
    val networkAndServicePermissionLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestMultiplePermissions()) {

            nativeSendHomeScreenViewModel.syncLocalNetworkPermission(isGranted = hasLocalNetworkPermission(hostActivity = hostActivity))
            if (isEnablingForegroundService) {

                isEnablingForegroundService = false
                nativeSendSettingScreenViewModel.enableForegroundServiceAfterPermission()

            }

        }
    val receiveNotificationPermissionLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission()) { granted ->

            if (granted) {

                enableReceiveNotificationsOrOpenSettings(
                    hostActivity = hostActivity,
                    nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
                    notificationSettingsLauncher = notificationSettingsLauncher,
                )

            } else {

                nativeSendSettingScreenViewModel.showError(
                    title = "通知权限未开启",
                    message = "通知权限未开启，接收完成通知保持关闭",
                )

            }

        }

    // 页面生命周期
    LifecycleEventEffect(event = Lifecycle.Event.ON_RESUME) {

        nativeSendHomeScreenViewModel.syncLocalNetworkPermission(isGranted = hasLocalNetworkPermission(hostActivity = hostActivity))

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

            if (hasLocalNetworkPermission(hostActivity = hostActivity)) {

                nativeSendHomeScreenViewModel.syncLocalNetworkPermission(isGranted = true)

            }
            val missing =
                buildList {

                    if (!hasLocalNetworkPermission(hostActivity = hostActivity)) add(LOCAL_NETWORK_PERMISSION)

                }
            if (missing.isNotEmpty() && !hasRequestedNetworkPermission) {

                networkAndServicePermissionLauncher.launch(missing.toTypedArray())
                if (LOCAL_NETWORK_PERMISSION in missing) hasRequestedNetworkPermission = true

            }

        }
            .onErr { error ->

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
                                !hasLocalNetworkPermission(hostActivity = hostActivity)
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

                            nativeSendHomeScreenViewModel.syncLocalNetworkPermission(isGranted = true)

                        }

                    }

                }

            }
                .onErr { error ->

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

                        val missingForegroundServicePermissions =
                            listMissingForegroundServicePermissions(hostActivity = hostActivity)
                        if (missingForegroundServicePermissions.isEmpty()) {

                            nativeSendSettingScreenViewModel.enableForegroundServiceAfterPermission()

                        } else {

                            isEnablingForegroundService = true
                            networkAndServicePermissionLauncher.launch(missingForegroundServicePermissions.toTypedArray())
                            if (LOCAL_NETWORK_PERMISSION in missingForegroundServicePermissions) hasRequestedNetworkPermission = true

                        }

                    }
                    SettingScreenUiEffect.EnableReceiveNotifications -> {

                        val needsReceiveNotificationPermission =
                            !hasReceiveNotificationPermission(hostActivity = hostActivity)
                        if (needsReceiveNotificationPermission) {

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

                            enableReceiveNotificationsOrOpenSettings(
                                hostActivity = hostActivity,
                                nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
                                notificationSettingsLauncher = notificationSettingsLauncher,
                            )

                        }

                    }

                }

            }
                .onErr { error ->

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
        onDispose {

            hostWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        }

    }
    SideEffect {

        WindowCompat
            .getInsetsController(
                hostWindow,
                hostWindow.decorView,
            )
            .apply {

                isAppearanceLightStatusBars = shouldUseDarkSystemBarIcons
                isAppearanceLightNavigationBars = shouldUseDarkSystemBarIcons

            }

    }

}

// 通知设置
/**
 * 检查应用与频道通知状态，具备权限时启用接收通知，否则打开对应的系统设置。
 *
 * @param hostActivity 用于判断当前系统授权并构造应用或频道通知设置入口的宿主 Activity。
 * @param nativeSendSettingScreenViewModel 查询通知能力；允许通知时保存启用状态，查询或启动失败时发布设置错误。
 * @param notificationSettingsLauncher 已注册结果回调的启动器；需要系统设置时启动，返回后重新检查并启用通知。
 */
private fun enableReceiveNotificationsOrOpenSettings(
    hostActivity: Activity,
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    notificationSettingsLauncher: ActivityResultLauncher<Intent>,
) {

    nativeSendSettingScreenViewModel
        .canPostReceiveNotifications()
        .onOk { canPostReceiveNotifications ->

            if (canPostReceiveNotifications) {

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

/**
 * 根据应用和频道的通知状态打开相应系统设置，平台异常转换为设置领域错误。
 *
 * @param hostActivity 用于查询应用通知开关并提供应用包名的宿主 Activity。
 * @param nativeSendSettingScreenViewModel 接收系统设置无法打开时产生的领域错误，不在失败时启用通知偏好。
 * @param notificationSettingsLauncher 启动应用或接收频道通知设置的结果启动器，返回结果由根布局已注册的回调处理。
 */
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
            if (!NotificationManagerCompat
                    .from(hostActivity)
                    .areNotificationsEnabled() ||
                !hasReceiveNotificationPermission(hostActivity = hostActivity)
            ) {

                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(
                        android.provider.Settings.EXTRA_APP_PACKAGE,
                        hostActivity.packageName,
                    )

            } else {

                Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(
                        android.provider.Settings.EXTRA_APP_PACKAGE,
                        hostActivity.packageName,
                    )
                    .putExtra(
                        android.provider.Settings.EXTRA_CHANNEL_ID,
                        RECEIVE_NOTIFICATION_CHANNEL_ID,
                    )

            }
        notificationSettingsLauncher.launch(notificationSettingsIntent)

    }
        .onErr { error ->

            nativeSendSettingScreenViewModel.reportError(error = error)

        }

}
