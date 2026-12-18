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

/** 承载应用窗口、根布局与系统外部分享入口。 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    // 外部分享与中控状态
    private val nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel by viewModels()

    // Activity 生命周期

    /**
     * 初始化边到边窗口、首次外部分享解析与唯一根布局。
     *
     * @param savedInstanceState 系统恢复的 Activity 状态；非空时跳过首次分享解析，避免旋转或重建后重复添加共享项。
     */
    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {

            resolveIncomingSharedContent(shareIntent = intent)

        }
        setContent {

            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            ) {

                NativeSendLayout()

            }

        }

    }

    /**
     * 接收已运行 Activity 的新分享 Intent，并解析到现有中控 ViewModel。
     *
     * @param intent 本次启动交付的新 Intent；会替换 Activity 当前 Intent，并将支持的分享内容加入现有中控。
     */
    override fun onNewIntent(
        intent: Intent
    ) {

        super.onNewIntent(intent)
        setIntent(intent)
        resolveIncomingSharedContent(shareIntent = intent)

    }

    // 系统分享内容解析

    /**
     * 解析系统单项或多项分享，读取失败直接发送文件领域错误。
     *
     * @param shareIntent 外部分享入口；支持单项文件、文字与多项文件，空值或其他 action 不添加内容。
     */
    private fun resolveIncomingSharedContent(
        shareIntent: Intent?
    ) {

        catchingResult(
            mapError = { error ->

                FileError(
                    message = "无法读取分享内容：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                    title = "读取分享内容失败",
                )

            },
        ) {

            when (shareIntent?.action) {

                Intent.ACTION_SEND -> {

                    IntentCompat
                        .getParcelableExtra(
                            shareIntent,
                            Intent.EXTRA_STREAM,
                            Uri::class.java,
                        )
                        ?.let { uri ->

                            nativeSendHomeScreenViewModel.resolveSharedUris(
                                sharedUris = listOf(uri.toString()),
                            )

                        } ?: shareIntent
                        .getCharSequenceExtra(Intent.EXTRA_TEXT)
                        ?.toString()
                        ?.let(nativeSendHomeScreenViewModel::addCharacters)

                }
                Intent.ACTION_SEND_MULTIPLE -> {

                    IntentCompat
                        .getParcelableArrayListExtra(
                            shareIntent,
                            Intent.EXTRA_STREAM,
                            Uri::class.java,
                        )
                        ?.let { uris ->

                            nativeSendHomeScreenViewModel.resolveSharedUris(
                                sharedUris = uris.map(Uri::toString),
                            )

                        }

                }

            }
            Unit

        }
            .onErr { error ->

                nativeSendHomeScreenViewModel.reportError(error = error)

            }

    }

}
