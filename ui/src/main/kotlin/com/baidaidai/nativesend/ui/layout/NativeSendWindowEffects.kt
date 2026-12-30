package com.baidaidai.nativesend.ui.layout

import android.view.Window
import android.view.WindowManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat

/**
 * 根据当前主题调整系统栏图标，窗口离开组合时清除屏幕常亮标记。
 *
 * @param hostWindow 当前宿主 Activity 的窗口，重新创建宿主后不再持有旧窗口。
 * @param isKeepScreenOnEnabled 为 true 时在当前窗口可见期间阻止休眠。
 */
@Composable
fun NativeSendWindowEffects(
    hostWindow: Window,
    isKeepScreenOnEnabled: Boolean,
) {

    // 窗口常亮仅在当前宿主生效
    DisposableEffect(
        key1 = isKeepScreenOnEnabled,
        key2 = hostWindow,
    ) {

        if (isKeepScreenOnEnabled) {

            hostWindow.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        } else {

            hostWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        }
        onDispose {

            hostWindow.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        }

    }

    // 系统栏图标跟随当前主题的表面亮度
    val shouldUseDarkSystemBarIcons = MaterialTheme.colorScheme.surface.luminance() > 0.5f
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
