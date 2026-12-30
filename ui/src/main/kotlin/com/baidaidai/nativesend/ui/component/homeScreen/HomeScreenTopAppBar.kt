package com.baidaidai.nativesend.ui.component.homeScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.component.common.BrandMark
import com.baidaidai.nativesend.ui.component.common.StatusPill

/**
 * 由根布局在中控页装载品牌顶栏和本机在线指示。
 *
 * @param modifier 应用于可折叠顶栏。
 * @param topAppBarScrollBehavior 根布局创建并绑定到页面滚动容器的折叠行为。
 * @param isDeviceOnline 本机已获得局域网权限且正在监听时为 true。
 */
@Composable
fun HomeScreenTopAppBar(
    modifier: Modifier = Modifier,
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

            StatusPill(
                isDeviceOnline = isDeviceOnline,
                label = if (isDeviceOnline) "本机在线" else "未连接",
                modifier = Modifier.padding(end = 16.dp)
            )

        },
        scrollBehavior = topAppBarScrollBehavior,
        modifier = modifier
    )

}

/** 预览本机在线时的中控顶栏。 */
@Preview
@Composable
private fun HomeScreenTopAppBarPreview() {

    MaterialTheme {

        HomeScreenTopAppBar(
            topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(),
            isDeviceOnline = true,
        )

    }

}
