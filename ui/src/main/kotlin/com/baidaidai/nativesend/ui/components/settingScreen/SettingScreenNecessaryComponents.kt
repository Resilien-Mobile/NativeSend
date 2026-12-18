package com.baidaidai.nativesend.ui.components.settingScreen

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable

/** 提供由根布局装载的设置固定界面组件，页面只承载可滚动内容。 */
object SettingScreenNecessaryComponents {

    /**
     * 为设置页提供统一的可折叠大顶栏，沿用根布局传入的滚动行为。
     *
     * @param topAppBarScrollBehavior 根布局持有的折叠行为，随当前设置页滚动并在切换目的地时重新创建。
     */
    @OptIn(
        ExperimentalMaterial3Api::class,
        ExperimentalMaterial3ExpressiveApi::class,
    )
    @Composable
    fun SettingScreenTopAppBar(
        topAppBarScrollBehavior: TopAppBarScrollBehavior,
    ) {

        LargeFlexibleTopAppBar(
            title = {

                Text(text = "设置")

            },
            scrollBehavior = topAppBarScrollBehavior,
        )

    }

}
