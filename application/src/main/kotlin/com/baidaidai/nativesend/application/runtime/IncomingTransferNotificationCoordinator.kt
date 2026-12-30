package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.notification.gateway.NotificationGateway
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * 按界面可见性将同一个待审批请求交给底部面板或通知，审批完成和超时后清除对应通知。
 *
 * @property transferGateway 提供当前待审批请求；请求只有在用户尚未作出选择时存在。
 * @property notificationGateway 发布和清除独立于完成提醒开关的后台审批通知。
 */
class IncomingTransferNotificationCoordinator @Inject constructor(
    private val transferGateway: TransferGateway,
    private val notificationGateway: NotificationGateway,
) {

    // 后台审批通知生命周期

    /**
     * 仅为不可见界面的待审批请求发布一次通知；回到界面、接受、拒绝或超时后清除它。
     *
     * @param applicationVisibilityState 根布局持续同步的可见性；可见时由全局接收面板处理，不重复通知。
     * @param foregroundServiceRunningState 常驻服务完成前台通知注册后的实际状态；只有运行中才允许发布关联服务的 CallStyle。
     * @return 通知发布、清除或权限不可用的领域错误流；通知不可用不会自动接受任何内容。
     */
    fun observeIncomingTransferNotifications(
        applicationVisibilityState: StateFlow<Boolean>,
        foregroundServiceRunningState: StateFlow<Boolean>,
    ): Flow<NotificationError> = flow {

        var notifiedRequestId: String? = null
        combine(
            transferGateway
                .observeTransferState()
                .map { transferState ->

                    transferState.incoming

                }
                .distinctUntilChanged(),
            applicationVisibilityState,
            foregroundServiceRunningState,
        ) { incomingRequest, isApplicationVisible, isForegroundServiceRunning ->

            incomingRequest.takeIf {

                !isApplicationVisible && isForegroundServiceRunning

            }

        }
            .distinctUntilChanged()
            .collect { incomingRequest ->

                val previousRequestId = notifiedRequestId
                if (previousRequestId != null) {

                    notificationGateway
                        .clearIncomingTransferNotification(requestId = previousRequestId)
                        .onErr { notificationError ->

                            emit(value = notificationError)

                        }

                }
                notifiedRequestId = incomingRequest?.id
                if (incomingRequest != null) {

                    notificationGateway
                        .postIncomingTransferNotification(incomingRequest = incomingRequest)
                        .onOk { wasNotificationPosted ->

                            if (!wasNotificationPosted) {

                                emit(
                                    value = NotificationError(
                                        title = "接收请求等待确认",
                                        message = "后台接收请求通知不可用，请打开应用确认接收，或在系统设置中允许接收请求通知。",
                                    ),
                                )

                            }

                        }
                        .onErr { notificationError ->

                            emit(value = notificationError)

                        }

                }

            }

    }

}
