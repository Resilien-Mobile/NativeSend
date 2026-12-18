package com.baidaidai.nativesend.ui.layout

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.onErr

/**
 * 同步当前宿主任务在最近任务列表中的可见性，返回应用时重新应用真实持久化偏好。
 *
 * @param nativeSendSettingScreenViewModel 提供没有占位默认值的任务偏好流，并将平台失败交给独立错误流。
 * @param hostActivity 当前应用窗口；只修改它所属的任务，不结束页面或改变接收服务。
 */
@Composable
fun NativeSendTaskVisibilityEffects(
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    hostActivity: Activity,
) {

    // 只记住已读取的真实偏好，首次读取前不使用 false 覆盖系统任务状态
    var latestTaskVisibilityPreference by remember(nativeSendSettingScreenViewModel) {

        mutableStateOf<Boolean?>(value = null)

    }

    // 偏好落盘即同步，离开页面期间完成的保存也能应用到仍存在的任务
    LaunchedEffect(
        key1 = nativeSendSettingScreenViewModel,
        key2 = hostActivity,
    ) {

        nativeSendSettingScreenViewModel.hiddenFromRecentsPreference.collect { isHiddenFromRecents ->

            latestTaskVisibilityPreference = isHiddenFromRecents
            syncHostTaskVisibility(
                hostActivity = hostActivity,
                isHiddenFromRecents = isHiddenFromRecents,
            )
                .onErr { runtimeError ->

                    nativeSendSettingScreenViewModel.reportError(error = runtimeError)

                }

        }

    }

    // 恢复、新启动或系统选择器回流后重新核对任务标记；后台时不撤销隐藏
    LifecycleEventEffect(event = Lifecycle.Event.ON_RESUME) {

        latestTaskVisibilityPreference?.let { isHiddenFromRecents ->

            syncHostTaskVisibility(
                hostActivity = hostActivity,
                isHiddenFromRecents = isHiddenFromRecents,
            )
                .onErr { runtimeError ->

                    nativeSendSettingScreenViewModel.reportError(error = runtimeError)

                }

        }

    }

}

/**
 * 仅改变宿主任务根 Intent 的最近任务排除标记，标记已一致时不重复调用系统写入。
 *
 * @param hostActivity 要同步的当前 Activity；已经销毁或结束中的宿主无需再修改任务。
 * @param isHiddenFromRecents true 从最近任务列表隐藏，false 恢复显示；不结束 Activity、不移除任务、不停止服务。
 * @return 同步或无需处理时为 Ok；任务查询、匹配或系统更新失败时返回保留原始原因的运行时领域错误。
 */
@Suppress("DEPRECATION")
fun syncHostTaskVisibility(
    hostActivity: Activity,
    isHiddenFromRecents: Boolean,
): Result<Unit, RuntimeError> = catchingResult(
    mapError = { error ->

        RuntimeError(
            title = "后台任务显示设置失败",
            message = "无法修改最近任务列表中的显示状态：${error.localizedMessage ?: "请重新打开应用后重试"}",
            cause = error,
        )

    },
) {

    if (hostActivity.isFinishing || hostActivity.isDestroyed) return@catchingResult
    val activityManager = requireNotNull(value = hostActivity.getSystemService(ActivityManager::class.java)) {

        "系统任务服务不可用"

    }
    // 跳过已失效任务，并复用匹配时的快照，避免再次读取时任务已经消失。
    val (
        hostTask,
        hostTaskInformation,
    ) = requireNotNull(
        value = activityManager.appTasks
            .asSequence()
            .mapNotNull { appTask ->

                val taskInformation = appTask.taskInfo ?: return@mapNotNull null
                val appTaskId = if (Build.VERSION.SDK_INT >= 29) {

                    taskInformation.taskId

                } else {

                    taskInformation.id

                }
                if (appTaskId == hostActivity.taskId) {

                    appTask to taskInformation

                } else {

                    null

                }

            }
            .firstOrNull(),
    ) {

        "无法找到当前应用的后台任务"

    }
    val isCurrentlyHidden = hostTaskInformation.baseIntent.flags and Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS != 0
    if (isCurrentlyHidden != isHiddenFromRecents) {

        hostTask.setExcludeFromRecents(isHiddenFromRecents)

    }

}
