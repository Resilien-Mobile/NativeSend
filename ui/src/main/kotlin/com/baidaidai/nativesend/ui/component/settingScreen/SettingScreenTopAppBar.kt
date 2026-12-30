package com.baidaidai.nativesend.ui.component.settingScreen

import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

/**
 * 在根布局的顶栏插槽展示设置页标题。
 *
 * @param modifier 应用于可折叠顶栏。
 * @param topAppBarScrollBehavior 根布局持有的折叠行为，随设置页内容滚动。
 */
@Composable
fun SettingScreenTopAppBar(
    modifier: Modifier = Modifier,
    topAppBarScrollBehavior: TopAppBarScrollBehavior,
) {

    LargeFlexibleTopAppBar(
        title = {

            Text(text = "设置")

        },
        scrollBehavior = topAppBarScrollBehavior,
        modifier = modifier
    )

}

/** 预览设置页展开时的顶栏。 */
@Preview
@Composable
private fun SettingScreenTopAppBarPreview() {

    MaterialTheme {

        SettingScreenTopAppBar(
            topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(),
        )

    }

}
