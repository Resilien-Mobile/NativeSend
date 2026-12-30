package com.baidaidai.nativesend.ui.layout

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.uistate.ReceivedCharactersActionType
import com.baidaidai.nativesend.ui.uistate.resolveIncomingCharactersUri
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk

/**
 * 执行用户在接收文字弹窗中主动请求的复制与 URI 查看操作，失败沿根布局错误通道展示并保留正文。
 *
 * @param nativeSendHomeScreenViewModel 提供带完整正文的一次性平台操作，并接收成功提示与原始领域错误。
 * @param hostActivity 当前可见宿主，用于用户主动点击后的系统 ACTION_VIEW；不会使用 ACTION_CALL 或本地文件 URI。
 */
@Composable
fun ReceivedCharactersPlatformEffects(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    hostActivity: Activity,
) {

    // 现代剪贴板入口，只在用户明确点击复制后写入
    val clipboard = LocalClipboard.current

    // 平台系统操作与领域错误反馈
    LaunchedEffect(
        key1 = nativeSendHomeScreenViewModel,
        key2 = hostActivity,
        key3 = clipboard,
    ) {

        nativeSendHomeScreenViewModel.receivedCharactersActions.collect { receivedCharactersAction ->

            catchingResult(
                mapError = { error ->

                    when (receivedCharactersAction.actionType) {

                        ReceivedCharactersActionType.Copy -> {

                            FileError(
                                title = "无法复制文本",
                                message = "系统未能写入剪贴板，请重试。完整文本仍保留在当前弹窗中。",
                                cause = error,
                            )

                        }
                        ReceivedCharactersActionType.OpenUri -> {

                            FileError(
                                title = "无法打开链接",
                                message = "没有可用的应用可以打开此链接，或系统暂时不允许打开，请检查对应应用后重试。",
                                cause = error,
                            )

                        }

                    }

                },
            ) {

                when (receivedCharactersAction.actionType) {

                    ReceivedCharactersActionType.Copy -> {

                        clipboard.setClipEntry(
                            clipEntry = ClipEntry(
                                clipData = ClipData.newPlainText(
                                    "收到的文本",
                                    receivedCharactersAction.characters,
                                ),
                            ),
                        )

                    }
                    ReceivedCharactersActionType.OpenUri -> {

                        val incomingUri = requireNotNull(
                            value = resolveIncomingCharactersUri(characters = receivedCharactersAction.characters),
                        ) {

                            "收到的正文不是支持打开的单个链接"

                        }
                        hostActivity.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse(incomingUri),
                            ),
                        )

                    }

                }

            }
                .onOk {

                    nativeSendHomeScreenViewModel.reportReceivedCharactersActionCompleted(
                        actionType = receivedCharactersAction.actionType,
                    )

                }
                .onErr { fileError ->

                    nativeSendHomeScreenViewModel.reportError(error = fileError)

                }

        }

    }

}
