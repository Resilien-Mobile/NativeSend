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
 * 由根布局在中控页装载品牌顶栏和核心状态入口。
 *
 * @param modifier 应用于可折叠顶栏。
 * @param topAppBarScrollBehavior 根布局创建并绑定到页面滚动容器的折叠行为。
 * @param isCoreRunning 局域网核心正在监听时为 true。
 * @param isCoreRestarting 正在重启时优先显示重启状态并禁止重复操作。
 * @param onRequestCoreRestart 点击状态胶囊时请求确认强制重启。
 */
@Composable
fun HomeScreenTopAppBar(
    modifier: Modifier = Modifier,
    topAppBarScrollBehavior: TopAppBarScrollBehavior,
    isCoreRunning: Boolean,
    isCoreRestarting: Boolean,
    onRequestCoreRestart: () -> Unit,
) {

    // 重启期间监听器会短暂离线，不闪现未运行状态。
    val coreStatusLabel = when {

        isCoreRestarting -> {

            "重启中"

        }

        isCoreRunning -> {

            "核心正常"

        }

        else -> {

            "核心未运行"

        }

    }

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
                isActive = isCoreRunning && !isCoreRestarting,
                label = coreStatusLabel,
                enabled = !isCoreRestarting,
                onClickLabel = "强制重启核心",
                onClick = onRequestCoreRestart,
                modifier = Modifier.padding(end = 16.dp)
            )

        },
        scrollBehavior = topAppBarScrollBehavior,
        modifier = modifier
    )

}

/** 预览核心运行时的中控顶栏。 */
@Preview
@Composable
private fun HomeScreenTopAppBarPreview() {

    MaterialTheme {

        HomeScreenTopAppBar(
            topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(),
            isCoreRunning = true,
            isCoreRestarting = false,
            onRequestCoreRestart = {},
        )

    }

}
