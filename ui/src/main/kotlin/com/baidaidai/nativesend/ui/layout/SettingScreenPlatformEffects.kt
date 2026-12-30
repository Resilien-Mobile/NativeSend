package com.baidaidai.nativesend.ui.layout

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import com.baidaidai.nativesend.core.notification.RECEIVE_NOTIFICATION_CHANNEL_ID
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.setting.error.SettingError
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.baidaidai.nativesend.ui.uistate.SettingScreenUiEffect
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk

/**
 * 注册设置页的目录选择与通知授权回调，按用户请求进入系统设置或申请服务权限。
 *
 * @param hostActivity 当前宿主，用于保留目录的访问授权与查询系统权限。
 * @param nativeSendSettingScreenViewModel 提供设置事件，接收授权结果和平台操作错误。
 * @param onEnableForegroundService 用户明确开启前台接收时，请求根布局协调网络与通知权限。
 */
@Composable
fun SettingScreenPlatformEffects(
    hostActivity: Activity,
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    onEnableForegroundService: () -> Unit,
) {

    // 仅在获得持久读写授权后记录用户选择的目录
    val directoryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { directoryUri ->

        if (directoryUri == null) return@rememberLauncherForActivityResult
        acquireReceiveDirectoryAccess(
            hostActivity = hostActivity,
            directoryUri = directoryUri,
        )
            .onOk(nativeSendSettingScreenViewModel::syncReceiveDirectory)
            .onErr(nativeSendSettingScreenViewModel::reportError)

    }

    // 从系统设置返回后只校验一次，仍未允许时提示用户，不再次跳转
    val notificationSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {

        nativeSendSettingScreenViewModel.enableReceiveNotificationsAfterPermission()

    }

    /**
     * 从权限回调或主动启用入口打开系统通知设置，失败时保留原偏好并上报错误。
     *
     * @param hasRuntimePermission 是否已经获得运行时通知权限，已授权时可进一步定位到频道。
     */
    fun openNotificationSettings(
        hasRuntimePermission: Boolean,
    ) {

        catchingResult(
            mapError = { cause ->

                SettingError(
                    title = "无法打开通知设置",
                    message = "无法打开通知设置，请在系统设置中允许 NativeSend 通知",
                    cause = cause,
                )

            },
        ) {

            notificationSettingsLauncher.launch(
                createReceiveNotificationSettingsIntent(
                    hostActivity = hostActivity,
                    hasRuntimePermission = hasRuntimePermission,
                ),
            )

        }
            .onErr(nativeSendSettingScreenViewModel::reportError)

    }

    // 运行时授权与应用、频道开关相互独立
    var hasRequestedNotificationPermission by rememberSaveable {

        mutableStateOf(value = false)

    }
    val enableReceiveNotifications = {

        nativeSendSettingScreenViewModel.enableReceiveNotificationsAfterPermission(
            onPermissionUnavailable = {

                openNotificationSettings(hasRuntimePermission = true)

            },
        )

    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->

        if (granted) {

            enableReceiveNotifications()

        } else {

            nativeSendSettingScreenViewModel.showError(
                title = "通知权限未开启",
                message = "通知权限未开启，接收完成通知保持关闭",
            )

        }

    }

    // 服务授权回调随宿主更新，事件流始终由此处单独消费
    val enableForegroundService by rememberUpdatedState(newValue = onEnableForegroundService)
    LaunchedEffect(
        key1 = nativeSendSettingScreenViewModel,
        key2 = hostActivity,
    ) {

        nativeSendSettingScreenViewModel.uiEffects.collect { uiEffect ->

            catchingResult(
                mapError = { cause ->

                    SettingError(
                        title = "设置操作失败",
                        message = cause.localizedMessage ?: "无法完成设置操作，请检查系统权限和应用",
                        cause = cause,
                    )

                },
            ) {

                when (uiEffect) {

                    SettingScreenUiEffect.PickDirectory -> {

                        directoryPickerLauncher.launch(null)

                    }

                    SettingScreenUiEffect.EnableForegroundService -> {

                        enableForegroundService()

                    }

                    SettingScreenUiEffect.EnableReceiveNotifications -> {

                        val permission = Manifest.permission.POST_NOTIFICATIONS
                        when {

                            hasReceiveNotificationPermission(hostActivity = hostActivity) -> {

                                enableReceiveNotifications()

                            }

                            hasRequestedNotificationPermission &&
                                !hostActivity.shouldShowRequestPermissionRationale(permission) -> {

                                openNotificationSettings(hasRuntimePermission = false)

                            }

                            else -> {

                                notificationPermissionLauncher.launch(permission)
                                hasRequestedNotificationPermission = true

                            }

                        }

                    }

                }

            }
                .onErr(nativeSendSettingScreenViewModel::reportError)

        }

    }

}

/**
 * 为后续后台保存获取目录的持久读写权限。
 *
 * @param hostActivity 用于访问当前用户的内容解析器。
 * @param directoryUri 用户在系统目录选择器中明确授权的树 URI。
 * @return 授权成功时返回可保存的目录 URI，系统拒绝时返回保留原始原因的设置错误。
 */
private fun acquireReceiveDirectoryAccess(
    hostActivity: Activity,
    directoryUri: Uri,
): Result<String, SettingError> = catchingResult(
    mapError = { cause ->

        SettingError(
            title = "保存位置不可用",
            message = "无法获得文件夹访问权限，请重新选择",
            cause = cause,
        )

    },
) {

    hostActivity.contentResolver.takePersistableUriPermission(
        directoryUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
    )
    directoryUri.toString()

}

/**
 * 通知不可用时选择应用通知设置或接收完成频道的设置入口。
 *
 * @param hostActivity 指定当前应用并查询应用级通知开关。
 * @param hasRuntimePermission 当前请求是否已通过运行时授权，未通过时直接转至应用设置。
 * @return 指向系统通知设置的 Intent，返回后由设置页重新校验权限。
 */
private fun createReceiveNotificationSettingsIntent(
    hostActivity: Activity,
    hasRuntimePermission: Boolean,
): Intent {

    val canConfigureChannel = hasRuntimePermission && NotificationManagerCompat
        .from(hostActivity)
        .areNotificationsEnabled()
    val action = if (canConfigureChannel) {

        Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS

    } else {

        Settings.ACTION_APP_NOTIFICATION_SETTINGS

    }
    return Intent(action)
        .putExtra(Settings.EXTRA_APP_PACKAGE, hostActivity.packageName)
        .apply {

            if (canConfigureChannel) {

                putExtra(Settings.EXTRA_CHANNEL_ID, RECEIVE_NOTIFICATION_CHANNEL_ID)

            }

        }

}
