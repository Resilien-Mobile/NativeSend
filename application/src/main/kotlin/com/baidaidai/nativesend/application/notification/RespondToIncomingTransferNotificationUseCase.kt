package com.baidaidai.nativesend.application.notification

import com.baidaidai.nativesend.application.runtime.TransferRuntimeCoordinator
import com.baidaidai.nativesend.application.transfer.ObserveTransferStateUseCase
import com.baidaidai.nativesend.application.transfer.RespondToTransferUseCase
import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.github.michaelbull.result.onErr
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 在进程作用域处理后台接收审批操作，并可靠结束系统广播的异步处理窗口。
 *
 * @property observeTransferStateUseCase 读取当前待审批批次，阻止旧通知响应其他接收请求。
 * @property respondToTransferUseCase 将接收或拒绝决定交给仍然有效的批次；首次决定后由引擎保证幂等。
 * @property notificationGateway 按原请求标识清理审批通知，不影响其他请求和接收完成提醒。
 * @property transferRuntimeCoordinator 接管通知操作或资源清理失败，保留到界面错误通道。
 * @property applicationScope 与进程同寿命的作用域，避免后台通知操作依赖 Activity 生命周期。
 */
class RespondToIncomingTransferNotificationUseCase @Inject constructor(
    private val observeTransferStateUseCase: ObserveTransferStateUseCase,
    private val respondToTransferUseCase: RespondToTransferUseCase,
    private val notificationGateway: NotificationGateway,
    private val transferRuntimeCoordinator: TransferRuntimeCoordinator,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {

    // 通知决定与广播生命周期

    /**
     * 仅响应仍然待确认的指定请求；过期或重复操作只清理原通知，不启动接收服务或创建新会话。
     *
     * @param requestId 用户点击的通知所绑定的原始待审批会话标识。
     * @param isAccepted 接收按钮为 true，拒绝按钮为 false；不根据通知正文点击或移除动作推断。
     * @param onResponseFinished 无论审批、清理或协程取消是否成功，都尝试调用一次以结束 goAsync 广播；回调异常进入领域错误通道。
     */
    operator fun invoke(
        requestId: String,
        isAccepted: Boolean,
        onResponseFinished: () -> Unit,
    ) {

        val hasFinishedResponse = AtomicBoolean(false)
        val responseJob = applicationScope.launch {

            try {

                respondToCurrentIncomingTransfer(
                    requestId = requestId,
                    isAccepted = isAccepted,
                )

            } finally {

                finishNotificationResponse(
                    hasFinishedResponse = hasFinishedResponse,
                    onResponseFinished = onResponseFinished,
                )

            }

        }
        // 即使作用域在执行协程体前取消，系统广播也必须释放，原子标记避免重复 finish。
        responseJob.invokeOnCompletion {

            finishNotificationResponse(
                hasFinishedResponse = hasFinishedResponse,
                onResponseFinished = onResponseFinished,
            )

        }

    }

    /**
     * 校验当前待审批请求后传递决定，并撤销属于原请求的通知。
     *
     * @param requestId 通知绑定的批次标识；不匹配当前请求时不触发审批。
     * @param isAccepted 允许接收为 true，拒绝为 false。
     */
    private fun respondToCurrentIncomingTransfer(
        requestId: String,
        isAccepted: Boolean,
    ) {

        catchingResult(
            mapError = { error ->

                NotificationError(
                    message = "无法处理接收确认操作：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )

            },
        ) {

            if (observeTransferStateUseCase()
                    .value
                    .incoming
                    ?.id == requestId) {

                respondToTransferUseCase(
                    requestId = requestId,
                    isAccepted = isAccepted,
                )

            }

        }
            .onErr { notificationError ->

                transferRuntimeCoordinator.reportRuntimeError(error = notificationError)

            }
        notificationGateway
            .clearIncomingTransferNotification(requestId = requestId)
            .onErr { notificationError ->

                transferRuntimeCoordinator.reportRuntimeError(error = notificationError)

            }

    }

    /**
     * 通过原子标记将广播结束回调限定为一次，并把回调异常转换为通知领域错误。
     *
     * @param hasFinishedResponse 本次广播专用的完成标记，协程 finally 与完成监听共享同一实例。
     * @param onResponseFinished 释放系统异步广播资源的回调，只允许首次完成者调用。
     */
    private fun finishNotificationResponse(
        hasFinishedResponse: AtomicBoolean,
        onResponseFinished: () -> Unit,
    ) {

        if (!hasFinishedResponse.compareAndSet(false, true)) return
        catchingResult(
            mapError = { error ->

                NotificationError(
                    message = "无法结束接收确认广播：${error.localizedMessage ?: "未知错误"}",
                    cause = error,
                )

            },
        ) {

            onResponseFinished()

        }
            .onErr { notificationError ->

                transferRuntimeCoordinator.reportRuntimeError(error = notificationError)

            }

    }

}
