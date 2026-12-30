package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * 为每个目的地保留独立滚动位置，并将底栏避让放入内容末尾，使内容可滚过悬浮导航背部。
 *
 * ```kotlin
 * ScreenContent(contentPadding = contentPadding) {
 *     SectionHeading(number = "01", title = "选择分享内容")
 * }
 * ```
 *
 * @param modifier 添加到可滚动页面最外层的布局约束。
 * @param contentPadding 根布局计算的避让；顶部和水平值限制容器，底部值加入滚动内容末尾以避让悬浮导航。
 * @param content 在独立滚动 ColumnScope 内组合的页面内容，项目之间使用统一的竖向间距。
 */
@Composable
fun ScreenContent(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    content: @Composable ColumnScope.() -> Unit,
) {

    // 页面滚动与布局方向
    val scrollState = rememberScrollState()
    val layoutDirection = LocalLayoutDirection.current

    // 顶部避让应用栏，底部留白随内容滚动
    Column(
        verticalArrangement = Arrangement.spacedBy(space = 24.dp),
        content = content,
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = contentPadding.calculateStartPadding(layoutDirection = layoutDirection),
                top = contentPadding.calculateTopPadding(),
                end = contentPadding.calculateEndPadding(layoutDirection = layoutDirection),
            )
            .consumeWindowInsets(paddingValues = contentPadding)
            .verticalScroll(state = scrollState)
            .padding(horizontal = 24.dp)
            .padding(
                top = 24.dp,
                bottom = 28.dp + contentPadding.calculateBottomPadding(),
            )
    )

}

/** 预览内容区的水平与垂直边距。 */
@Preview(showBackground = true)
@Composable
private fun ScreenContentPreview() {

    MaterialTheme {

        ScreenContent(
            contentPadding = PaddingValues(bottom = 64.dp),
            modifier = Modifier.height(height = 200.dp)
        ) {

            SectionHeading(number = "01", title = "选择分享内容")
            Text("将文件发送给附近设备")

        }

    }

}
