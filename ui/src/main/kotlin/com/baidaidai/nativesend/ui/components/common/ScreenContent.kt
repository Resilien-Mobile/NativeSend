package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Each Navigation3 destination owns an independent, saveable scroll position. */
@Composable
fun ScreenContent(content: @Composable ColumnScope.() -> Unit) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize()
            .verticalScroll(state = scrollState)
            .padding(horizontal = 24.dp)
            .padding(
                top = 24.dp,
                bottom = 28.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(space = 24.dp),
        content = content,
    )
}
