package com.baidaidai.nativesend.ui.component.common.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.VerticalSpacer
import com.baidaidai.nativesend.ui.theme.getExpressiveListItemShape

/**
 * 按 Expressive 首尾圆角组合设置项，统一分区标题与相邻项目间距。
 *
 * ```kotlin
 * SettingsGroup(
 *     title = "设备与网络",
 *     items = listOf(deviceNameRow, networkPortRow),
 * )
 * ```
 *
 * @param modifier 分组标题和设置项外层的布局约束。
 * @param title 该组设置的分区标题，显示在列表上方。
 * @param items 按显示顺序提供的设置行插槽，组合时逐项调用，并依位置应用首尾圆角与间距。
 */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    title: String,
    items: List<@Composable () -> Unit>,
) {

    Column(modifier = modifier.fillMaxWidth()) {

        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp)
        )
        VerticalSpacer(height = 12.dp)
        items.forEachIndexed { index, item ->

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(
                        shape = getExpressiveListItemShape(
                            index = index,
                            list = items,
                        ),
                    )
            ) {

                item()

            }
            if (index < items.lastIndex) {

                VerticalSpacer(height = 2.dp)

            }

        }

    }

}

/** 预览同时包含入口与开关的分组圆角。 */
@Preview(showBackground = true)
@Composable
private fun SettingsGroupPreview() {

    MaterialTheme {

        SettingsGroup(
            title = "设备与网络",
            items = listOf(
                {

                    SettingRow(
                        iconRes = R.drawable.material_symbols_smartphone,
                        title = "设备名称",
                        subtitle = "我的手机",
                        onClick = {},
                    )

                },
                {

                    SettingSwitch(
                        iconRes = R.drawable.material_symbols_download,
                        title = "允许接收文件",
                        subtitle = "关闭接收时也会关闭前台服务",
                        checked = true,
                        onCheckedChange = {},
                    )

                },
            ),
        )

    }

}
