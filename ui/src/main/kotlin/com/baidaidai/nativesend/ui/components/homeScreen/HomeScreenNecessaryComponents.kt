package com.baidaidai.nativesend.ui.components.homeScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.components.common.BrandMark
import com.baidaidai.nativesend.ui.components.common.StatusPill

object HomeScreenNecessaryComponents {
    @OptIn(
        ExperimentalMaterial3Api::class,
        ExperimentalMaterial3ExpressiveApi::class,
    )
    @Composable
    fun HomeScreenTopAppBar(
        topAppBarScrollBehavior: TopAppBarScrollBehavior,
        isDeviceOnline: Boolean,
    ) {
        LargeFlexibleTopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(space = 10.dp),
                ) {
                    BrandMark(modifier = Modifier.size(size = 32.dp))
                    Text(text = "NativeSend")
                }
            },
            actions = {
                Box(modifier = Modifier.padding(end = 16.dp)) {
                    StatusPill(
                        online = isDeviceOnline,
                        label = if (isDeviceOnline) "本机在线" else "未连接",
                    )
                }
            },
            scrollBehavior = topAppBarScrollBehavior,
        )
    }
}
