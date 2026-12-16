package com.baidaidai.nativesend.ui.components.settingScreen

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable

object SettingScreenNecessaryComponents {
    @OptIn(
        ExperimentalMaterial3Api::class,
        ExperimentalMaterial3ExpressiveApi::class,
    )
    @Composable
    fun SettingScreenTopAppBar(
        topAppBarScrollBehavior: TopAppBarScrollBehavior,
    ) {
        LargeFlexibleTopAppBar(
            title = { Text(text = "设置") },
            scrollBehavior = topAppBarScrollBehavior,
        )
    }
}
