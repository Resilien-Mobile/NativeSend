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
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.ui.model.NativeSendViewModel
import com.baidaidai.nativesend.ui.uistate.UiEffect
import java.io.File

// 管理根布局的系统回调、权限请求和窗口状态。
@Composable
fun NativeSendPlatformEffects(
    nativeSendViewModel: NativeSendViewModel,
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
        nativeSendViewModel.enableReceiveNotificationsAfterPermission()
    }

    val filePickerLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            uris.forEach { uri ->
                runCatching {
                    hostActivity.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            nativeSendViewModel.addUris(uris = uris.map(Uri::toString))
        }
    val mediaPickerLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickMultipleVisualMedia(100),
        ) { uris ->
            uris.forEach { uri ->
                runCatching {
                    hostActivity.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            nativeSendViewModel.addUris(uris = uris.map(Uri::toString))
        }
    val directoryPickerLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let {
                runCatching {
                    hostActivity.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }.onSuccess { nativeSendViewModel.updateSaveDirectory(uri = uri.toString()) }
                    .onFailure { nativeSendViewModel.showMessage(message = "无法获得文件夹访问权限，请重新选择") }
            }
        }
    val networkAndServicePermissionLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestMultiplePermissions()) {
            nativeSendViewModel.setNetworkPermission(granted = hasNetworkPermission(hostActivity = hostActivity))
            if (isEnablingForegroundService) {
                isEnablingForegroundService = false
                nativeSendViewModel.enableForegroundServiceAfterPermission()
            }
        }
    val receiveNotificationPermissionLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission()) { granted ->
            if (granted && nativeSendViewModel.canPostReceiveNotifications()) {
                nativeSendViewModel.enableReceiveNotificationsAfterPermission()
            } else if (granted) {
                openReceiveNotificationSettings(
                    hostActivity = hostActivity,
                    nativeSendViewModel = nativeSendViewModel,
                    notificationSettingsLauncher = notificationSettingsLauncher,
                )
            } else {
                nativeSendViewModel.showMessage(message = "通知权限未开启，接收完成通知保持关闭")
            }
        }

    // 页面生命周期
    LifecycleEventEffect(event = Lifecycle.Event.ON_RESUME) {
        nativeSendViewModel.setNetworkPermission(granted = hasNetworkPermission(hostActivity = hostActivity))
    }
    LifecycleStartEffect(key1 = nativeSendViewModel) {
        nativeSendViewModel.setUiVisible(visible = true)
        onStopOrDispose {
            if (!hostActivity.isChangingConfigurations) {
                nativeSendViewModel.setUiVisible(visible = false)
            }
        }
    }

    // 权限申请与界面事件
    LaunchedEffect(key1 = nativeSendViewModel) {
        if (hasNetworkPermission(hostActivity = hostActivity)) {
            nativeSendViewModel.setNetworkPermission(granted = true)
        }
        val missing =
            buildList {
                if (!hasNetworkPermission(hostActivity = hostActivity)) add(LOCAL_NETWORK_PERMISSION)
            }
        if (missing.isNotEmpty() && !hasRequestedNetworkPermission) {
            if (LOCAL_NETWORK_PERMISSION in missing) hasRequestedNetworkPermission = true
            networkAndServicePermissionLauncher.launch(missing.toTypedArray())
        }
        nativeSendViewModel.uiEffects.collect { uiEffect ->
            when (uiEffect) {
                UiEffect.PickFiles -> filePickerLauncher.launch(arrayOf("*/*"))
                UiEffect.PickMedia ->
                    mediaPickerLauncher.launch(
                        PickVisualMediaRequest(
                            mediaType = ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                        ),
                    )
                UiEffect.PickDirectory -> directoryPickerLauncher.launch(null)
                UiEffect.RequestNetworkPermission ->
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
                            hasRequestedNetworkPermission = true
                            networkAndServicePermissionLauncher.launch(arrayOf(LOCAL_NETWORK_PERMISSION))
                        }
                    } else {
                        nativeSendViewModel.setNetworkPermission(granted = true)
                    }
                UiEffect.EnableForegroundService -> {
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
                        nativeSendViewModel.enableForegroundServiceAfterPermission()
                    } else {
                        isEnablingForegroundService = true
                        if (LOCAL_NETWORK_PERMISSION in servicePermissions) hasRequestedNetworkPermission = true
                        networkAndServicePermissionLauncher.launch(servicePermissions.toTypedArray())
                    }
                }
                UiEffect.EnableReceiveNotifications -> {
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
                                nativeSendViewModel = nativeSendViewModel,
                                notificationSettingsLauncher = notificationSettingsLauncher,
                            )
                        } else {
                            hasRequestedReceiveNotificationPermission = true
                            receiveNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else if (nativeSendViewModel.canPostReceiveNotifications()) {
                        nativeSendViewModel.enableReceiveNotificationsAfterPermission()
                    } else {
                        openReceiveNotificationSettings(
                            hostActivity = hostActivity,
                            nativeSendViewModel = nativeSendViewModel,
                            notificationSettingsLauncher = notificationSettingsLauncher,
                        )
                    }
                }
                is UiEffect.OpenFile ->
                    openReceivedFile(
                        hostActivity = hostActivity,
                        nativeSendViewModel = nativeSendViewModel,
                        receivedFileUri = uiEffect.uri,
                        mimeType = uiEffect.mimeType,
                    )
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

// 已接收文件
private fun openReceivedFile(
    hostActivity: Activity,
    nativeSendViewModel: NativeSendViewModel,
    receivedFileUri: String,
    mimeType: String,
) {
    runCatching {
        val uri =
            receivedFileUri.toUri().let { parsed ->
                if (parsed.scheme == "file") {
                    FileProvider.getUriForFile(
                        hostActivity,
                        "${hostActivity.packageName}.files",
                        File(requireNotNull(parsed.path)),
                    )
                } else {
                    parsed
                }
            }
        val openIntent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(
                    uri,
                    mimeType,
                ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        hostActivity.startActivity(
            Intent.createChooser(
                openIntent,
                "打开文件",
            ),
        )
    }.onFailure { nativeSendViewModel.showMessage(message = "无法打开文件，请确认文件仍存在且已安装支持此格式的应用") }
}

// 通知设置
private fun openReceiveNotificationSettings(
    hostActivity: Activity,
    nativeSendViewModel: NativeSendViewModel,
    notificationSettingsLauncher: ActivityResultLauncher<Intent>,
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
    runCatching { notificationSettingsLauncher.launch(notificationSettingsIntent) }.onFailure {
        nativeSendViewModel.showMessage(message = "无法打开通知设置，请在系统设置中允许 NativeSend 通知")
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
