package com.baidaidai.nativesend.ui.layout

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.error.NativeSendError
import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.ui.model.NativeSendHomeScreenViewModel
import com.baidaidai.nativesend.ui.uistate.HomeScreenUiEffect
import com.github.michaelbull.result.onErr

/**
 * 在宿主生命周期内注册文件与媒体选择器，消费中控的一次性系统操作。
 *
 * @param nativeSendHomeScreenViewModel 发出选择和授权事件，接收共享内容及平台错误。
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

    // 授权回调更新时保留唯一的事件消费者
    val requestNetworkPermission by rememberUpdatedState(newValue = onRequestNetworkPermission)
    LaunchedEffect(key1 = nativeSendHomeScreenViewModel) {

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
 * 根据用户发起的操作区分选择器与授权失败，保留平台原因供排查。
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

    HomeScreenUiEffect.RequestNetworkPermission -> createNetworkPermissionError(cause = cause)

}
