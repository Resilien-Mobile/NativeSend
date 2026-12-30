package com.baidaidai.nativesend.ui.layout

import android.content.ClipData
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiEffect
import com.github.michaelbull.result.onErr

/**
 * 在宿主生命周期内注册文件与媒体选择器，消费中控的一次性系统操作。
 *
 * @param nativeSendHomeScreenViewModel 发出选择、剪贴板读取和授权事件，接收共享内容及平台错误。
 * @param onRequestNetworkPermission 用户请求局域网授权时由根布局决定申请权限还是转到系统设置。
 */
@Composable
fun HomeScreenPlatformEffects(
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
    onRequestNetworkPermission: () -> Unit,
) {

    // 两种选择器都将完整的 URI 列表交给同一解析流程
    val onContentSelected: (List<Uri>) -> Unit = { selectedUris ->

        nativeSendHomeScreenViewModel.resolveSharedUris(
            sharedUris = selectedUris.map(Uri::toString),
        )

    }
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = onContentSelected,
    )
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(100),
        onResult = onContentSelected,
    )

    // 仅保留系统接口，消费用户点击事件时再读取剪贴板。
    val clipboard = LocalClipboard.current
    val windowInfo = LocalWindowInfo.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    // 授权回调更新时保留唯一的事件消费者
    val requestNetworkPermission by rememberUpdatedState(newValue = onRequestNetworkPermission)
    LaunchedEffect(
        key1 = nativeSendHomeScreenViewModel,
        key2 = lifecycle,
        key3 = clipboard,
    ) {

        nativeSendHomeScreenViewModel.uiEffects.collect { uiEffect ->

            catchingResult(
                mapError = { cause ->

                    uiEffect.toPlatformError(cause = cause)

                },
            ) {

                when (uiEffect) {

                    HomeScreenUiEffect.PickFiles -> {

                        filePickerLauncher.launch(arrayOf("*/*"))

                    }

                    HomeScreenUiEffect.PickMedia -> {

                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(
                                mediaType = ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                            ),
                        )

                    }

                    HomeScreenUiEffect.ReadClipboard -> {

                        // 窗口已失焦时丢弃过期请求，避免切回应用时读取另一份内容。
                        if (lifecycle.currentState != Lifecycle.State.RESUMED || !windowInfo.isWindowFocused) {

                            return@collect

                        }
                        addClipboardItemsToSelection(
                            clipData = clipboard.getClipEntry()?.clipData,
                            nativeSendHomeScreenViewModel = nativeSendHomeScreenViewModel,
                        )

                    }

                    HomeScreenUiEffect.RequestNetworkPermission -> {

                        requestNetworkPermission()

                    }

                }

            }
                .onErr(nativeSendHomeScreenViewModel::reportError)

        }

    }

}

/**
 * 按剪贴板条目的实际内容选择导入方式。一个条目有多个表示时优先使用原始 URI，
 * 仅将 content URI 交给文件解析流程读取类型和内容，网页地址作为文字，不执行 Intent。
 *
 * @param clipData 本次点击读取的剪贴板快照，系统未提供内容时为 null。
 * @param nativeSendHomeScreenViewModel 将文字和文件加入待发送清单，未找到可用条目时显示提示。
 */
private fun addClipboardItemsToSelection(
    clipData: ClipData?,
    nativeSendHomeScreenViewModel: NativeSendHomeScreenViewModel,
) {

    if (clipData == null) return nativeSendHomeScreenViewModel.reportEmptyClipboard()
    val sharedUris = mutableListOf<String>()
    val sharedCharacters = mutableListOf<String>()
    repeat(times = clipData.itemCount) { index ->

        val item = clipData.getItemAt(index)
        val uri = item.uri?.normalizeScheme()
        val characters = item.text
        when {

            uri?.scheme == ContentResolver.SCHEME_CONTENT -> {

                sharedUris += uri.toString()

            }
            uri?.scheme == "http" || uri?.scheme == "https" -> {

                sharedCharacters += uri.toString()

            }
            !characters.isNullOrBlank() -> {

                sharedCharacters += characters.toString()

            }

        }

    }

    if (sharedCharacters.isEmpty() && sharedUris.isEmpty()) {

        return nativeSendHomeScreenViewModel.reportEmptyClipboard()

    }

    // 文件按来源批量去重，保留同一份剪贴板中的独立文字项目。
    sharedCharacters.forEach(nativeSendHomeScreenViewModel::addCharacters)
    nativeSendHomeScreenViewModel.resolveSharedUris(sharedUris = sharedUris)

}

/**
 * 根据用户发起的操作区分选择器、剪贴板与授权失败，保留平台原因供排查。
 *
 * @param cause 无法启动对应系统操作的原始异常。
 * @return 由中控错误流展示的文件或运行时领域错误。
 */
private fun HomeScreenUiEffect.toPlatformError(
    cause: Throwable,
): NativeSendError = when (this) {

    HomeScreenUiEffect.PickFiles -> FileError(
        title = "无法选择文件",
        message = cause.localizedMessage ?: "无法打开文件选择器，请检查系统文件管理器",
        cause = cause,
    )

    HomeScreenUiEffect.PickMedia -> FileError(
        title = "无法选择照片",
        message = cause.localizedMessage ?: "无法打开照片选择器，请检查系统媒体应用",
        cause = cause,
    )

    HomeScreenUiEffect.ReadClipboard -> FileError(
        title = "无法读取剪贴板",
        message = "请重新复制后重试",
        cause = cause,
    )

    HomeScreenUiEffect.RequestNetworkPermission -> createNetworkPermissionError(cause = cause)

}
