package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/**
 * 为确认类弹窗提供统一插槽与说明分隔，正文的高度和滚动由调用方控制。
 *
 * @param onDismissRequest 用户返回或点击弹窗外部时触发的关闭请求；是否允许关闭由调用方决定。
 * @param confirmButton 确认操作的组合插槽，在弹窗按钮区组合；点击行为由插槽内按钮自行绑定。
 * @param dismissButton 可选的取消操作组合插槽，为 null 时不显示取消按钮。
 * @param icon 可选的顶部图标组合插槽，为 null 时不保留图标内容。
 * @param title 可选的弹窗标题组合插槽。
 * @param subtitle 可选的说明组合插槽，和正文同时存在时在两者之间插入分隔线。
 * @param content 可选的正文组合插槽，需要滚动或高度限制时由传入内容提供。
 * @param dialogProperties 弹窗的系统关闭策略；需要用户明确选择时禁用返回和外部点击关闭。
 */
@Composable
fun ExpressiveDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    subtitle: @Composable (() -> Unit)? = null,
    content: @Composable (() -> Unit)? = null,
    dialogProperties: DialogProperties = DialogProperties(),
) {

    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        properties = dialogProperties,
        text = if (subtitle != null || content != null) {

            {

                Column(modifier = Modifier.fillMaxWidth()) {

                    subtitle?.invoke()
                    if (subtitle != null && content != null) {

                        VerticalSpacer(height = 12.dp)
                        HorizontalDivider(
                            modifier = Modifier.fillMaxWidth(),
                            thickness = 1.dp,
                        )
                        VerticalSpacer(height = 12.dp)

                    }
                    content?.invoke()

                }

            }

        } else {

            null

        },
    )

}
