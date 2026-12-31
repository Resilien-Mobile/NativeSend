package com.baidaidai.nativesend.ui.component.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * 以圆点、颜色和文字展示可操作的状态，由调用方持有状态并处理点击。
 * 使用 Material 可点击表面保留最小触控区，不扩大胶囊的可见背景。
 *
 * ```kotlin
 * StatusPill(
 *     isActive = true,
 *     label = "核心正常",
 *     enabled = true,
 *     onClickLabel = "强制重启核心",
 *     onClick = onRequestCoreRestart,
 * )
 * ```
 *
 * @param modifier 状态容器的位置与大小。
 * @param isActive 状态是否正常，决定圆点与容器的配色。
 * @param label 与当前状态对应的可见说明。
 * @param enabled 是否允许用户触发操作。
 * @param onClickLabel 面向无障碍服务的操作说明。
 * @param onClick 可操作时点击胶囊触发的回调。
 */
@Composable
fun StatusPill(
    modifier: Modifier = Modifier,
    isActive: Boolean,
    label: String,
    enabled: Boolean,
    onClickLabel: String,
    onClick: () -> Unit,
) {

    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        color = if (isActive) {

            colors.primaryContainer

        } else {

            colors.surfaceContainerHigh

        },
        shape = CircleShape,
        modifier = modifier.semantics {

            role = Role.Button
            if (enabled) {

                this.onClick(
                    label = onClickLabel,
                    action = null,
                )

            }

        }
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space = 6.dp),
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 6.dp,
            )
        ) {

            Box(
                modifier = Modifier
                    .size(size = 6.dp)
                    .background(
                        color = if (isActive) colors.primary else colors.outline,
                        shape = CircleShape,
                    )
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isActive) {

                    colors.onPrimaryContainer

                } else {

                    colors.onSurfaceVariant

                },
            )

        }

    }

}

/** 预览可触发操作的核心状态胶囊。 */
@Preview(showBackground = true)
@Composable
private fun StatusPillPreview() {

    MaterialTheme {

        StatusPill(
            isActive = true,
            label = "核心正常",
            enabled = true,
            onClickLabel = "强制重启核心",
            onClick = {},
        )

    }

}
