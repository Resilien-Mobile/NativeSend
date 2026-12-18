package com.baidaidai.nativesend.service.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.baidaidai.nativesend.application.notification.RespondToIncomingTransferNotificationUseCase
import com.baidaidai.nativesend.domain.notification.gateway.ACCEPT_INCOMING_TRANSFER_ACTION
import com.baidaidai.nativesend.domain.notification.gateway.INCOMING_TRANSFER_REQUEST_ID_EXTRA
import com.baidaidai.nativesend.domain.notification.gateway.REJECT_INCOMING_TRANSFER_ACTION
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** 接收未导出的通知审批广播，将有效动作交给进程作用域处理，不启动 Activity 或持续服务。 */
@AndroidEntryPoint
class IncomingTransferActionReceiver : BroadcastReceiver() {

    // 当前批次通知审批与异步广播生命周期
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
            ?.getStringExtra(INCOMING_TRANSFER_REQUEST_ID_EXTRA)
            ?.takeIf { incomingRequestId ->

                incomingRequestId.isNotBlank()

            }
            ?: return
        val pendingBroadcastResult = goAsync()
        respondToIncomingTransferNotificationUseCase(
            requestId = requestId,
            isAccepted = isAccepted,
            onResponseFinished = pendingBroadcastResult::finish,
        )

    }

}
