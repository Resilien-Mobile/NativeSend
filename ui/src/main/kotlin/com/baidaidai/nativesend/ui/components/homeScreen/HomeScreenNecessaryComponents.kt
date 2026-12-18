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

/** 提供由根布局装载的中控固定界面组件，页面只承载可滚动内容。 */
object HomeScreenNecessaryComponents {

    /**
     * 为中控提供统一的品牌顶栏与本机在线指示，滚动行为由根布局持有。
     *
     * @param topAppBarScrollBehavior 由根布局统一创建并接入 nestedScroll 的折叠行为，此组件仅将其绑定到顶栏。
     * @param isDeviceOnline 本机监听服务正在运行且已获得局域网权限时为 true，用于在线状态文案与着色。
     */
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
                        isDeviceOnline = isDeviceOnline,
                        label = if (isDeviceOnline) "本机在线" else "未连接",
                    )

                }

            },
            scrollBehavior = topAppBarScrollBehavior,
        )

    }

}
