package com.baidaidai.nativesend.ui.components.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.ui.R

@Composable
fun WarningDialog(
    error: NativeSendError,
    onDismiss: () -> Unit,
) {
    ExpressiveDialog(
        onDismissRequest = {},
        icon = {
            Icon(
                painter = painterResource(id = R.drawable.material_symbols_info),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text(text = error.title) },
        content = {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(state = rememberScrollState()),
            ) {
                Text(
                    text = error.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text(text = "知道了")
            }
        },
    )
}
