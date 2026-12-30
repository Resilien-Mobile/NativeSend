package com.baidaidai.nativesend.service.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.baidaidai.nativesend.application.notification.RespondToIncomingTransferNotificationUseCase
import com.baidaidai.nativesend.core.notification.ACCEPT_INCOMING_TRANSFER_ACTION
import com.baidaidai.nativesend.core.notification.INCOMING_TRANSFER_REQUEST_ID_EXTRA
import com.baidaidai.nativesend.core.notification.REJECT_INCOMING_TRANSFER_ACTION
import com.baidaidai.nativesend.application.runtime.TransferRuntimeCoordinator
import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.github.michaelbull.result.onErr
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 接收未导出的通知审批广播，将有效动作交给进程作用域处理，不启动 Activity 或持续服务。 */
@AndroidEntryPoint
class IncomingTransferActionReceiver : BroadcastReceiver() {

    // 当前批次通知审批与异步广播生命周期
    @Inject @ApplicationScope lateinit var applicationScope: CoroutineScope
    @Inject lateinit var transferRuntimeCoordinator: TransferRuntimeCoordinator
    @Inject lateinit var respondToIncomingTransferNotificationUseCase: RespondToIncomingTransferNotificationUseCase

    /**
     * 只处理带非空请求标识的接收或拒绝动作，其他广播直接忽略。
     *
     * @param context 系统提供的 Receiver Context；实际审批由应用级依赖处理，不保留此 Context。
     * @param intent 指向本 Receiver 的显式通知广播，必须携带已知 action 和原始接收批次标识。
     */
    override fun onReceive(
        context: Context?,
        intent: Intent?,
    ) {

        val isAccepted = when (intent?.action) {

            ACCEPT_INCOMING_TRANSFER_ACTION -> {

                true

            }
            REJECT_INCOMING_TRANSFER_ACTION -> {

                false

            }
            else -> {

                return

            }

        }
        val requestId = intent
            .getStringExtra(INCOMING_TRANSFER_REQUEST_ID_EXTRA)
            ?.takeIf { incomingRequestId ->

                incomingRequestId.isNotBlank()

            }
            ?: return

        // 广播接收器独占 goAsync 结果，完成回调涵盖协程体尚未启动就被取消的情况。
        val pendingBroadcastResult = goAsync()
        val responseJob = applicationScope.launch {

            respondToIncomingTransferNotificationUseCase(
                requestId = requestId,
                isAccepted = isAccepted,
            )
                .onErr(transferRuntimeCoordinator::reportRuntimeError)

        }
        responseJob.invokeOnCompletion {

            catchingResult(
                mapError = { cause ->

                    NotificationError(
                        message = "无法结束接收确认广播",
                        cause = cause,
                    )

                },
            ) {

                pendingBroadcastResult.finish()

            }
                .onErr(transferRuntimeCoordinator::reportRuntimeError)

        }

    }

}
