package com.baidaidai.nativesend.ui.component.common.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.baidaidai.nativesend.ui.R

/**
 * 把整行设置项暴露为可访问的开关，点击行时通过 onCheckedChange 提交新值。
 *
 * ```kotlin
 * SettingSwitch(
 *     iconRes = R.drawable.material_symbols_notifications,
 *     title = "接收完成通知",
 *     checked = isNotificationEnabled,
 *     onCheckedChange = onUpdateNotifications,
 * )
 * ```
 *
 * @param modifier 整行开关的附加布局约束。
 * @param iconRes 开关项左侧的 drawable 资源 ID。
 * @param title 开关所控制行为的主标题。
 * @param subtitle 可选的状态或操作影响，标题已说明用途时省略。
 * @param checked 当前已保存或生效的开关状态，组件不在内部持有另一份状态。
 * @param onCheckedChange 行可用且用户切换时触发，传入期望的新布尔值，由调用方检查权限并保存。
 * @param enabled 是否允许用户切换；为 false 时整行禁用并降低不透明度。
 */
@Composable
fun SettingSwitch(
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {

    // 开关只负责绘制。整行使用同一个切换动作，避免无障碍服务读出两个开关。
    SettingListItem(
        iconRes = iconRes,
        title = title,
        subtitle = subtitle,
        modifier = modifier
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .alpha(alpha = if (enabled) 1f else 0.55f)
    ) {

        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
        )

    }

}

/** 预览启用时的接收通知开关。 */
@Preview(showBackground = true)
@Composable
private fun SettingSwitchPreview() {

    MaterialTheme {

        SettingSwitch(
            iconRes = R.drawable.material_symbols_notifications,
            title = "接收完成通知",
            checked = true,
            onCheckedChange = {},
        )

    }

}
