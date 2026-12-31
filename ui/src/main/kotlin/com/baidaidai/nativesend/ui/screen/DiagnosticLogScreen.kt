package com.baidaidai.nativesend.ui.screen

import android.content.ClipData
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogEntry
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.ui.component.common.ExpressiveDialog
import com.baidaidai.nativesend.ui.component.diagnosticLog.DiagnosticLogFilters
import com.baidaidai.nativesend.ui.component.diagnosticLog.DiagnosticLogItem
import com.baidaidai.nativesend.ui.component.diagnosticLog.label
import com.baidaidai.nativesend.ui.component.diagnosticLog.timeLabel
import com.baidaidai.nativesend.ui.model.DiagnosticLogViewModel
import com.github.michaelbull.result.fold
import kotlinx.coroutines.launch

/**
 * @param diagnosticLogViewModel 日志目的地提供的记录来源及清除入口。
 * @param snackbarHostState 根布局提供的提示栏，仅在用户主动复制后反馈结果。
 * @param contentPadding 根布局计算的系统栏和顶栏避让。
 */
@Composable
fun DiagnosticLogScreen(
    diagnosticLogViewModel: DiagnosticLogViewModel,
    snackbarHostState: SnackbarHostState,
    contentPadding: PaddingValues,
) {

    // 暂停只冻结当前快照，网络仍在记录。恢复或离开页面立即释放这份引用。
    val liveEntries by diagnosticLogViewModel.entries.collectAsStateWithLifecycle()
    var pausedEntries by remember { mutableStateOf<List<DiagnosticLogEntry>?>(value = null) }
    var isClearConfirmationVisible by rememberSaveable { mutableStateOf(value = false) }
    val displayedEntries = pausedEntries ?: liveEntries
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()

    // 查看与复制共用同一组筛选结果。
    val searchFieldState = rememberTextFieldState()
    val searchQuery = searchFieldState.text
        .toString()
        .trim()
    var selectedLevel by rememberSaveable { mutableStateOf<DiagnosticLogLevel?>(value = null) }
    val filteredEntries = remember(displayedEntries, selectedLevel, searchQuery) {

        displayedEntries.filter { entry ->

            (selectedLevel == null || entry.level == selectedLevel) &&
                entry.message.contains(other = searchQuery, ignoreCase = true)

        }

    }

    // 以固定的工具栏为列表起点，新日志在顶部出现；向下阅读时按记录 ID 保持位置。
    LazyColumn(
        contentPadding = PaddingValues(
            horizontal = 24.dp,
            vertical = 12.dp,
        ),
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues = contentPadding)
            .consumeWindowInsets(paddingValues = contentPadding)
            .imePadding()
    ) {

        item(key = "filters") {

            DiagnosticLogFilters(
                searchFieldState = searchFieldState,
                selectedLevel = selectedLevel,
                onLevelSelected = { selectedLevel = it },
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {

                Text(
                    text = "${filteredEntries.size} 条",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(weight = 1f)
                )
                TextButton(
                    onClick = { pausedEntries = if (pausedEntries == null) liveEntries else null },
                ) {

                    Text(text = if (pausedEntries == null) "暂停" else "继续")

                }
                TextButton(
                    enabled = filteredEntries.isNotEmpty(),
                    onClick = {

                        coroutineScope.launch {

                            val message = copyDiagnosticLog(
                                clipboard = clipboard,
                                entries = filteredEntries,
                            )
                            snackbarHostState.showSnackbar(message = message)

                        }

                    },
                ) {

                    Text(text = "复制")

                }
                TextButton(
                    enabled = displayedEntries.isNotEmpty() || liveEntries.isNotEmpty(),
                    onClick = { isClearConfirmationVisible = true },
                ) {

                    Text(text = "清空")

                }

            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        }
        if (filteredEntries.isEmpty()) {

            item {

                Text(
                    text = when {

                        displayedEntries.isNotEmpty() -> "没有匹配的日志"
                        pausedEntries != null -> "已暂停刷新"
                        else -> "暂无日志"

                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )

            }

        }
        items(
            items = filteredEntries,
            key = DiagnosticLogEntry::id,
        ) { entry ->

            DiagnosticLogItem(entry = entry)

        }

    }

    // 清空包含未显示的级别和暂停期间新写入的日志，确认后恢复实时查看。
    if (isClearConfirmationVisible) {

        ExpressiveDialog(
            title = { Text(text = "清空全部运行日志？") },
            onDismissRequest = { isClearConfirmationVisible = false },
            dismissButton = {

                TextButton(onClick = { isClearConfirmationVisible = false }) {

                    Text(text = "取消")

                }

            },
            confirmButton = {

                Button(
                    onClick = {

                        diagnosticLogViewModel.clearLog()
                        pausedEntries = null
                        isClearConfirmationVisible = false

                    },
                ) {

                    Text(text = "确认清空")

                }

            },
        )

    }

}

/** 在用户请求时按屏幕顺序复制已筛选的脱敏记录，系统拒绝剪贴板写入时返回明确提示。 */
private suspend fun copyDiagnosticLog(
    clipboard: Clipboard,
    entries: List<DiagnosticLogEntry>,
): String = catchingResult(
    mapError = { "无法复制日志，请重试" },
) {

    val text = entries.joinToString(separator = "\n") { entry ->

        "${entry.timeLabel} [${entry.level.label}] ${entry.message}"

    }
    clipboard.setClipEntry(
        clipEntry = ClipEntry(clipData = ClipData.newPlainText("NativeSend 运行日志", text)),
    )

}
    .fold(
        success = { "已复制 ${entries.size} 条日志" },
        failure = { it },
    )
