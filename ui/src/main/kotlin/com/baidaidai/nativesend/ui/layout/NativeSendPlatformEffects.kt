package com.baidaidai.nativesend.ui.layout

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.github.michaelbull.result.onErr

/**
 * 在根布局注册跨页面的系统回调，切换页面时仍能向原 ViewModel 交付结果。
 *
 * @param nativeSendHomeScreenViewModel 提供内容与网络授权事件，接收局域网授权和应用可见性变化。
 * @param nativeSendSettingScreenViewModel 提供目录、服务和通知授权事件，处理用户明确发起的服务启用请求。
 * @param isKeepScreenOnEnabled 窗口可见时是否阻止屏幕休眠。
 */
@Composable
fun NativeSendPlatformEffects(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    isKeepScreenOnEnabled: Boolean,
) {

    val hostActivity = requireNotNull(LocalActivity.current)

    // 两个入口只共享申请历史，授权结果分别交给各自的发起方
    var hasRequestedNetworkPermission by rememberSaveable {

        mutableStateOf(value = false)

    }
    val networkPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {

        nativeSendHomeScreenViewModel.syncLocalNetworkPermission()

    }
    val foregroundServicePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->

        if (LOCAL_NETWORK_PERMISSION in permissions) {

            nativeSendHomeScreenViewModel.syncLocalNetworkPermission()

        }
        // 服务用例负责校验网络权限。拒绝通知不阻止用户主动开启的服务。
        nativeSendSettingScreenViewModel.enableForegroundServiceAfterPermission()

    }

    // 从系统设置返回时刷新权限，配置变更期间保留现有传输
    LifecycleEventEffect(event = Lifecycle.Event.ON_RESUME) {

        nativeSendHomeScreenViewModel.syncLocalNetworkPermission()

    }
    LifecycleStartEffect(key1 = nativeSendHomeScreenViewModel) {

        nativeSendHomeScreenViewModel.syncUiVisibility(isVisible = true)
        onStopOrDispose {

            if (!hostActivity.isChangingConfigurations) {

                nativeSendHomeScreenViewModel.syncUiVisibility(isVisible = false)

            }

        }

    }

    // 启动时只自动申请一次，后续由用户点击中控授权入口
    val requestNetworkPermission = {

        networkPermissionLauncher.launch(LOCAL_NETWORK_PERMISSION)
        hasRequestedNetworkPermission = true

    }
    LaunchedEffect(key1 = nativeSendHomeScreenViewModel) {

        if (!hasRequestedNetworkPermission && !nativeSendHomeScreenViewModel.hasLocalNetworkPermission.value) {

            catchingResult(
                mapError = ::createNetworkPermissionError,
                block = requestNetworkPermission,
            )
                .onErr(nativeSendHomeScreenViewModel::reportError)

        }

    }

    // 中控和设置各自消费一次性事件，只有网络权限与服务启用需要跨页协调
    HomeScreenPlatformEffects(
        nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
        onRequestNetworkPermission = {

            if (nativeSendHomeScreenViewModel.hasLocalNetworkPermission.value) return@HomeScreenPlatformEffects
            if (hasRequestedNetworkPermission &&
                !hostActivity.shouldShowRequestPermissionRationale(LOCAL_NETWORK_PERMISSION)
            ) {

                hostActivity.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        "package:${hostActivity.packageName}".toUri(),
                    ),
                )

            } else {

                requestNetworkPermission()

            }

        },
    )
    SettingScreenPlatformEffects(
        hostActivity = hostActivity,
        nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
        onEnableForegroundService = {

            val missingPermissions = listMissingForegroundServicePermissions(
                hostActivity = hostActivity,
                hasLocalNetworkPermission = nativeSendHomeScreenViewModel.hasLocalNetworkPermission.value,
            )
            if (missingPermissions.isEmpty()) {

                nativeSendSettingScreenViewModel.enableForegroundServiceAfterPermission()

            } else {

                foregroundServicePermissionsLauncher.launch(missingPermissions.toTypedArray())
                if (LOCAL_NETWORK_PERMISSION in missingPermissions) hasRequestedNetworkPermission = true

            }

        },
    )
    ReceivedCharactersPlatformEffects(
        nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
        hostActivity = hostActivity,
    )
    NativeSendTaskVisibilityEffects(
        nativeSendSettingScreenViewModel = nativeSendSettingScreenViewModel,
        hostActivity = hostActivity,
    )

    NativeSendWindowEffects(
        hostWindow = hostActivity.window,
        isKeepScreenOnEnabled = isKeepScreenOnEnabled,
    )

}
