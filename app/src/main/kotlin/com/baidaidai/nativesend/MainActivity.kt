package com.baidaidai.nativesend

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.setting.model.ThemeMode
import com.baidaidai.nativesend.ui.model.NativeSendViewModel
import com.baidaidai.nativesend.ui.screens.NativeSendApp
import com.baidaidai.nativesend.ui.theme.NativesendTheme
import com.baidaidai.nativesend.ui.uistate.UiEffect
import dagger.hilt.android.AndroidEntryPoint
import java.io.File

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: NativeSendViewModel by viewModels()
    private var requestedNetworkPermission = false
    private var enablingForegroundService = false
    private var requestedReceiveNotificationPermission = false
    private val notificationSettings =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            model.enableReceiveNotificationsAfterPermission()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enablingForegroundService = savedInstanceState?.getBoolean("enablingForegroundService") ?: false
        requestedNetworkPermission = savedInstanceState?.getBoolean("requestedNetworkPermission") ?: false
        requestedReceiveNotificationPermission =
            savedInstanceState?.getBoolean("requestedReceiveNotificationPermission") ?: false
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleShareIntent(intent = intent)
        }
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            val files =
                rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenMultipleDocuments()) { uris ->
                    uris.forEach { uri ->
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                    }
                    model.addUris(uris = uris.map(Uri::toString))
                }
            val media =
                rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickMultipleVisualMedia(100),
                ) { uris ->
                    uris.forEach { uri ->
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                    }
                    model.addUris(uris = uris.map(Uri::toString))
                }
            val directory =
                rememberLauncherForActivityResult(contract = ActivityResultContracts.OpenDocumentTree()) { uri ->
                    uri?.let {
                        runCatching {
                            contentResolver.takePersistableUriPermission(
                                it,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                            )
                        }.onSuccess { model.updateSaveDirectory(uri = uri.toString()) }
                            .onFailure { model.showMessage(message = "无法获得文件夹访问权限，请重新选择") }
                    }
                }
            val permission =
                rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestMultiplePermissions()) {
                    model.setNetworkPermission(granted = hasNetworkPermission())
                    if (enablingForegroundService) {
                        enablingForegroundService = false
                        model.enableForegroundServiceAfterPermission()
                    }
                }
            val receiveNotificationPermission =
                rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted && model.canPostReceiveNotifications()) {
                        model.enableReceiveNotificationsAfterPermission()
                    } else if (granted) {
                        openReceiveNotificationSettings()
                    } else {
                        model.showMessage(message = "通知权限未开启，接收完成通知保持关闭")
                    }
                }
            LaunchedEffect(key1 = Unit) {
                if (hasNetworkPermission()) {
                    model.setNetworkPermission(granted = true)
                }
                val missing =
                    buildList {
                        if (!hasNetworkPermission()) add(LOCAL_NETWORK_PERMISSION)
                    }
                if (missing.isNotEmpty() && !requestedNetworkPermission) {
                    if (LOCAL_NETWORK_PERMISSION in missing) requestedNetworkPermission = true
                    permission.launch(missing.toTypedArray())
                }
                model.effects.collect { effect ->
                    when (effect) {
                        UiEffect.PickFiles -> files.launch(arrayOf("*/*"))
                        UiEffect.PickMedia ->
                            media.launch(
                                PickVisualMediaRequest(
                                    mediaType = ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                                ),
                            )
                        UiEffect.PickDirectory -> directory.launch(null)
                        UiEffect.RequestNetworkPermission ->
                            if (Build.VERSION.SDK_INT >= 37) {
                                if (requestedNetworkPermission &&
                                    !shouldShowRequestPermissionRationale(LOCAL_NETWORK_PERMISSION) &&
                                    !hasNetworkPermission()
                                ) {
                                    startActivity(
                                        Intent(
                                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            "package:$packageName".toUri(),
                                        ),
                                    )
                                } else {
                                    requestedNetworkPermission = true
                                    permission.launch(arrayOf(LOCAL_NETWORK_PERMISSION))
                                }
                            } else {
                                model.setNetworkPermission(granted = true)
                            }
                        UiEffect.EnableForegroundService -> {
                            val servicePermissions =
                                buildList {
                                    if (!hasNetworkPermission()) add(LOCAL_NETWORK_PERMISSION)
                                    if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                            this@MainActivity,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        add(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            if (servicePermissions.isEmpty()) {
                                model.enableForegroundServiceAfterPermission()
                            } else {
                                enablingForegroundService = true
                                if (LOCAL_NETWORK_PERMISSION in servicePermissions) requestedNetworkPermission = true
                                permission.launch(servicePermissions.toTypedArray())
                            }
                        }
                        UiEffect.EnableReceiveNotifications -> {
                            val needsPermission =
                                Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) != PackageManager.PERMISSION_GRANTED
                            if (needsPermission) {
                                if (requestedReceiveNotificationPermission &&
                                    !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
                                ) {
                                    openReceiveNotificationSettings()
                                } else {
                                    requestedReceiveNotificationPermission = true
                                    receiveNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else if (model.canPostReceiveNotifications()) {
                                model.enableReceiveNotificationsAfterPermission()
                            } else {
                                openReceiveNotificationSettings()
                            }
                        }
                        is UiEffect.OpenFile ->
                            openReceivedFile(
                                value = effect.uri,
                                mime = effect.mime,
                            )
                    }
                }
            }
            DisposableEffect(key1 = state.settings.isKeepScreenOnEnabled) {
                if (state.settings.isKeepScreenOnEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
            }
            val dark =
                when (state.settings.themeMode) {
                    ThemeMode.System -> isSystemInDarkTheme()
                    ThemeMode.Dark -> true
                    ThemeMode.Light -> false
                }
            SideEffect {
                WindowCompat
                    .getInsetsController(
                        window,
                        window.decorView,
                    ).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
            }
            NativesendTheme(
                darkTheme = dark,
                dynamicColor = state.settings.isDynamicColorEnabled,
            ) {
                NativeSendApp(
                    state = state,
                    actions = model,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Permission can be revoked in system settings while this activity is paused.
        model.setNetworkPermission(granted = hasNetworkPermission())
    }

    override fun onStart() {
        super.onStart()
        model.setUiVisible(visible = true)
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            model.setUiVisible(visible = false)
        }
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(
            "enablingForegroundService",
            enablingForegroundService,
        )
        outState.putBoolean(
            "requestedNetworkPermission",
            requestedNetworkPermission,
        )
        outState.putBoolean(
            "requestedReceiveNotificationPermission",
            requestedReceiveNotificationPermission,
        )
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent = intent)
    }

    private fun hasNetworkPermission() =
        Build.VERSION.SDK_INT < 37 ||
            ContextCompat.checkSelfPermission(
                this,
                LOCAL_NETWORK_PERMISSION,
            ) == PackageManager.PERMISSION_GRANTED

    private fun handleShareIntent(intent: Intent?) {
        intent?.getStringExtra(NotificationGateway.RECEIVED_TRANSFER_ID)?.takeIf { it.isNotBlank() }?.let {
            model.openReceivedTransfer(id = it)
            return
        }
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                IntentCompat
                    .getParcelableExtra(
                        intent,
                        Intent.EXTRA_STREAM,
                        Uri::class.java,
                    )?.let { model.addUris(uris = listOf(it.toString())) }
                    ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.let(model::addText)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                IntentCompat
                    .getParcelableArrayListExtra(
                        intent,
                        Intent.EXTRA_STREAM,
                        Uri::class.java,
                    )?.let { uris -> model.addUris(uris = uris.map(Uri::toString)) }
            }
        }
    }

    private fun openReceivedFile(
        value: String,
        mime: String,
    ) {
        runCatching {
            val uri =
                value.toUri().let { parsed ->
                    if (parsed.scheme == "file") {
                        FileProvider.getUriForFile(
                            this,
                            "$packageName.files",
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
                        mime,
                    ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(
                Intent.createChooser(
                    openIntent,
                    "打开文件",
                ),
            )
        }.onFailure { model.showMessage(message = "无法打开文件，请确认文件仍存在且已安装支持此格式的应用") }
    }

    private fun openReceiveNotificationSettings() {
        val settingsIntent =
            if (!NotificationManagerCompat.from(this).areNotificationsEnabled() ||
                (
                    Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                    )
            ) {
                Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                    android.provider.Settings.EXTRA_APP_PACKAGE,
                    packageName,
                )
            } else {
                Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(
                        android.provider.Settings.EXTRA_APP_PACKAGE,
                        packageName,
                    ).putExtra(
                        android.provider.Settings.EXTRA_CHANNEL_ID,
                        NotificationGateway.RECEIVE_CHANNEL_ID,
                    )
            }
        runCatching { notificationSettings.launch(settingsIntent) }.onFailure {
            model.showMessage(message = "无法打开通知设置，请在系统设置中允许 NativeSend 通知")
        }
    }

    companion object {
        private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
