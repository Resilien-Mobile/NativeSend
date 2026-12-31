package com.baidaidai.nativesend.ui.component.diagnosticLog

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.ui.R
import com.baidaidai.nativesend.ui.component.common.ExpressiveTextField

/**
 * @param modifier 应用于日志搜索和筛选区域。
 * @param searchFieldState 由日志页保存的搜索输入。
 * @param selectedLevel 当前级别，空值显示全部级别。
 * @param onLevelSelected 用户选择一个级别或恢复全部时触发。
 */
@Composable
fun DiagnosticLogFilters(
    modifier: Modifier = Modifier,
    searchFieldState: TextFieldState,
    selectedLevel: DiagnosticLogLevel?,
    onLevelSelected: (DiagnosticLogLevel?) -> Unit,
) {

    Column(
        verticalArrangement = Arrangement.spacedBy(space = 8.dp),
        modifier = modifier
    ) {

        ExpressiveTextField(
            textFieldState = searchFieldState,
            placeholder = "搜索日志",
            maxInputLength = 120,
            trailingIcon = {

                if (searchFieldState.text.isNotEmpty()) {

                    IconButton(onClick = searchFieldState::clearText) {

                        Icon(
                            painter = painterResource(id = R.drawable.material_symbols_close),
                            contentDescription = "清除搜索",
                        )

                    }

                }

            },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
            modifier = Modifier.horizontalScroll(state = rememberScrollState())
        ) {

            for (level in listOf(null) + DiagnosticLogLevel.entries) {

                FilterChip(
                    selected = selectedLevel == level,
                    onClick = { onLevelSelected(level) },
                    label = { Text(text = level?.label ?: "全部") },
                )

            }

        }

    }

}

/** 预览按警告级别搜索网络日志。 */
@Preview(showBackground = true)
@Composable
private fun DiagnosticLogFiltersPreview() {

    MaterialTheme {

        DiagnosticLogFilters(
            searchFieldState = rememberTextFieldState(initialText = "Wi-Fi"),
            selectedLevel = DiagnosticLogLevel.Warning,
            onLevelSelected = {},
        )

    }

}
