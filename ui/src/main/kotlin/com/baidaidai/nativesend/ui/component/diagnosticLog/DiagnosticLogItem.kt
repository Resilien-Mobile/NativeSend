package com.baidaidai.nativesend.ui.component.diagnosticLog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogEntry
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel

/**
 * @param modifier 应用于单条日志的外部布局。
 * @param entry 脱敏后的事件，支持长按选择摘要中的文字。
 */
@Composable
fun DiagnosticLogItem(
    modifier: Modifier = Modifier,
    entry: DiagnosticLogEntry,
) {

    val colors = MaterialTheme.colorScheme
    val levelColor = when (entry.level) {

        DiagnosticLogLevel.Debug -> colors.surfaceContainerHighest
        DiagnosticLogLevel.Info -> colors.primaryContainer
        DiagnosticLogLevel.Warning -> colors.tertiaryContainer
        DiagnosticLogLevel.Error -> colors.errorContainer

    }

    Column(
        verticalArrangement = Arrangement.spacedBy(space = 6.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
    ) {

        Row(
            horizontalArrangement = Arrangement.spacedBy(space = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {

            Surface(
                shape = MaterialTheme.shapes.small,
                color = levelColor,
            ) {

                Text(
                    text = entry.level.label,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(
                        horizontal = 8.dp,
                        vertical = 2.dp,
                    )
                )

            }
            Text(
                text = entry.timeLabel,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )

        }
        SelectionContainer {

            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodyMedium,
            )

        }

    }

}

/** 预览代理不可用时的警告。 */
@Preview(showBackground = true)
@Composable
private fun DiagnosticLogItemPreview() {

    MaterialTheme {

        DiagnosticLogItem(
            entry = DiagnosticLogEntry(
                id = 1L,
                timestampMillis = 1_700_000_000_123L,
                level = DiagnosticLogLevel.Warning,
                message = "Wi-Fi 直连受限，未找到可用的 VPN 本地代理",
            ),
        )

    }

}
