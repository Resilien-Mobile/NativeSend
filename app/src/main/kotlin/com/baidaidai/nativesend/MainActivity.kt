package com.baidaidai.nativesend

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.core.content.IntentCompat
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.ui.layout.NativeSendLayout
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.github.michaelbull.result.onErr
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleShareIntent(intent = intent)
        }
        setContent {
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            ) {
                NativeSendLayout()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent = intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        catchingResult(
            mapError = { error ->
                FileError(
                    message = "无法读取分享内容：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                    title = "读取分享内容失败",
                )
            },
        ) {
            when (intent?.action) {
                Intent.ACTION_SEND -> {
                    IntentCompat
                        .getParcelableExtra(
                            intent,
                            Intent.EXTRA_STREAM,
                            Uri::class.java,
                        )?.let { uri ->
                            nativeSendHomeScreenViewModel.resolveSharedUris(
                                sharedUris = listOf(uri.toString()),
                            )
                        } ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                            ?.toString()
                            ?.let(nativeSendHomeScreenViewModel::addCharacters)
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    IntentCompat
                        .getParcelableArrayListExtra(
                            intent,
                            Intent.EXTRA_STREAM,
                            Uri::class.java,
                        )?.let { uris ->
                            nativeSendHomeScreenViewModel.resolveSharedUris(
                                sharedUris = uris.map(Uri::toString),
                            )
                        }
                }
            }
            Unit
        }.onErr { error ->
            nativeSendHomeScreenViewModel.reportError(error = error)
        }
    }
}
