package com.baidaidai.nativesend.ui.components.historyScreen

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable

object HistoryScreenNecessaryComponents {
    @OptIn(
        ExperimentalMaterial3Api::class,
    )
    @Composable
    fun HistoryScreenTopAppBar(
        topAppBarScrollBehavior: TopAppBarScrollBehavior,
        isClearHistoryEnabled: Boolean,
        onClearHistoryClick: () -> Unit,
    ) {
        LargeFlexibleTopAppBar(
            title = { Text(text = "传输记录") },
            actions = {
                IconButton(
                    onClick = onClearHistoryClick,
                    enabled = isClearHistoryEnabled,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "清空记录",
                    )
                }
            },
            scrollBehavior = topAppBarScrollBehavior,
        )
    }
}
