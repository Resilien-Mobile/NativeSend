package com.baidaidai.nativesend.ui.component.diagnosticLog

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.R

/**
 * @param modifier 根布局为日志顶栏提供的外部约束。
 * @param topAppBarScrollBehavior 跟随日志列表滚动的折叠行为。
 * @param onBack 用户点击返回时移除日志目的地。
 */
@Composable
fun DiagnosticLogTopAppBar(
    modifier: Modifier = Modifier,
    topAppBarScrollBehavior: TopAppBarScrollBehavior,
    onBack: () -> Unit,
) {

    LargeFlexibleTopAppBar(
        title = { Text(text = "运行日志") },
        navigationIcon = {

            IconButton(onClick = onBack) {

                Icon(
                    painter = painterResource(id = R.drawable.material_symbols_arrow_forward),
                    contentDescription = "返回设置",
                    modifier = Modifier.rotate(degrees = 180f)
                )

            }

        },
        scrollBehavior = topAppBarScrollBehavior,
        modifier = modifier
    )

}

/** 预览展开的运行日志顶栏。 */
@Preview
@Composable
private fun DiagnosticLogTopAppBarPreview() {

    MaterialTheme {

        DiagnosticLogTopAppBar(
            topAppBarScrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(),
            onBack = {},
        )

    }

}
