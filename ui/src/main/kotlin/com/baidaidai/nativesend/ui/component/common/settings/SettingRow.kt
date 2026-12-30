package com.baidaidai.nativesend.ui.component.common.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.R

/**
 * 使用 Material ListItem 展示可点击的设置入口，尾部箭头表示进入后续操作。
 *
 * ```kotlin
 * SettingRow(
 *     iconRes = R.drawable.material_symbols_smartphone,
 *     title = "设备名称",
 *     subtitle = "我的手机",
 *     onClick = onEditAlias,
 * )
 * ```
 *
 * @param modifier 应用于整行点击区域的附加布局约束。
 * @param iconRes 设置项左侧的 drawable 资源 ID。
 * @param title 设置项的主标题，说明点击后操作的对象。
 * @param subtitle 当前值或补充说明，最多显示两行并在超出时省略。
 * @param onClick 用户点击整行时触发，由调用方打开输入弹窗、目录选择器等后续操作。
 */
@Composable
fun SettingRow(
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {

    SettingListItem(
        iconRes = iconRes,
        title = title,
        subtitle = subtitle,
        subtitleMaxLines = 2,
        modifier = modifier.clickable(onClick = onClick)
    ) {

        Icon(
            painter = painterResource(id = R.drawable.material_symbols_arrow_forward),
            contentDescription = null,
        )

    }

}

/** 预览可点击的设备名称入口。 */
@Preview(showBackground = true)
@Composable
private fun SettingRowPreview() {

    MaterialTheme {

        SettingRow(
            iconRes = R.drawable.material_symbols_smartphone,
            title = "设备名称",
            subtitle = "我的手机",
            onClick = {},
        )

    }

}
