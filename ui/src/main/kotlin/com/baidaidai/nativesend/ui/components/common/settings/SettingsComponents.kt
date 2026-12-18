package com.baidaidai.nativesend.ui.components.common.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.components.common.VerticalSpacer
import com.baidaidai.nativesend.ui.theme.getExpressiveListItemShape

// 分组容器与圆角
/**
 * 按 Expressive 首尾圆角组合设置项，统一分区标题与相邻项目间距。
 *
 * @param title 该组设置的分区标题，显示在列表上方。
 * @param items 按显示顺序提供的设置行插槽，组合时逐项调用，并依位置应用首尾圆角与间距。
 */
@Composable
fun SettingsGroup(
    title: String,
    items: List<@Composable () -> Unit>,
) {

    Column(modifier = Modifier.fillMaxWidth()) {

        Text(
            text = title,
            modifier = Modifier.padding(start = 4.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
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
                    ),
            ) {

                item()

            }
            if (index < items.lastIndex) {

                VerticalSpacer(height = 2.dp)

            }

        }

    }

}

// 可点击设置入口
/**
 * 使用 Material ListItem 展示可点击的设置入口，尾部箭头表示进入后续操作。
 *
 * @param iconRes 设置项左侧的 drawable 资源 ID。
 * @param title 设置项的主标题，说明点击后操作的对象。
 * @param subtitle 当前值或补充说明，最多显示两行并在超出时省略。
 * @param onClick 用户点击整行时触发，由调用方打开输入弹窗、目录选择器等后续操作。
 */
@Composable
fun SettingRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {

    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        supportingContent = {

            Text(
                text = subtitle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

        },
        leadingContent = {

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )

        },
        trailingContent = {

            Icon(
                painter = painterResource(id = R.drawable.material_symbols_arrow_forward),
                contentDescription = null,
            )

        },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {

        Text(text = title)

    }

}

// 布尔偏好开关
/**
 * 把整行设置项暴露为可访问的开关，点击行时通过 onCheckedChange 提交新值。
 *
 * @param iconRes 开关项左侧的 drawable 资源 ID。
 * @param title 开关所控制行为的主标题。
 * @param subtitle 开关当前行为、启用条件或限制的说明。
 * @param checked 当前已保存或生效的开关状态，组件不在内部持有另一份状态。
 * @param onCheckedChange 行可用且用户切换时触发，传入期望的新布尔值，由调用方检查权限并保存。
 * @param enabled 是否允许用户切换；为 false 时整行禁用并降低不透明度。
 */
@Composable
fun SettingSwitch(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {

    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .alpha(alpha = if (enabled) 1f else 0.55f),
        supportingContent = {

            Text(text = subtitle)

        },
        leadingContent = {

            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )

        },
        trailingContent = {

            Switch(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
            )

        },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {

        Text(text = title)

    }

}
