package com.baidaidai.nativesend.core.notification

import android.app.Notification
import android.app.Service
import android.content.pm.ServiceInfo
import android.os.Build
import javax.inject.Inject
import javax.inject.Singleton

/** 接收监听服务使用的唯一前台通知标识，审批样式和持续状态必须更新同一个系统记录。 */
const val TRANSFER_SERVICE_NOTIFICATION_ID = 53317

/**
 * 在真实前台服务实例上串行发布审批与进度通知，避免独立 CallStyle 被系统拒绝或进度覆盖审批。
 *
 * 平台调用异常由调用方的通知或运行时领域结果边界接管；服务销毁前必须解除关联。
 */
@Singleton
class TransferServiceNotificationHost @Inject constructor() {

    // 服务实例与最近的持续通知
    private val notificationLifecycleLock = Any()
    private var foregroundService: Service? = null
    private var latestServiceNotification: Notification? = null

    // 当前占用前台通知的审批请求
    private var displayedIncomingRequestId: String? = null

    // 服务生命周期关联

    /**
     * 记录已经成功进入前台的服务及其初始通知，随后才允许应用层公布运行状态。
     *
     * @param service 已完成首次 startForeground 的接收服务实例，不在此方法中创建或启动服务。
     * @param serviceNotification 首次前台注册使用的持续通知，审批结束前可由进度更新替换缓存。
     */
    fun attachForegroundService(
        service: Service,
        serviceNotification: Notification,
    ) {

        synchronized(notificationLifecycleLock) {

            foregroundService = service
            latestServiceNotification = serviceNotification
            displayedIncomingRequestId = null

        }

    }

    /**
     * 在服务退出前释放实例和通知引用，阻止稍后的审批清理重新发布已经停止的服务通知。
     *
     * @param service 正在销毁的实例；过期实例不能清理后续实例建立的关联。
     */
    fun detachForegroundService(
        service: Service,
    ) {

        synchronized(notificationLifecycleLock) {

            if (foregroundService !== service) return@synchronized
            foregroundService = null
            latestServiceNotification = null
            displayedIncomingRequestId = null

        }

    }

    // 接收审批与持续状态切换

    /**
     * 通过关联服务更新同一个前台通知；同锁内记住请求，避免进度更新覆盖系统审批按钮。
     *
     * @param requestId 当前待确认批次的稳定标识，后续清理必须仍与该标识匹配。
     * @param incomingNotification 包含系统拒绝与接听操作的 CallStyle 通知；只构建此对象不会授予接收权限。
     * @return 有关联服务并成功提交时为 true；服务尚未就绪或已经解除关联时为 false，平台异常交调用方包装。
     */
    fun publishIncomingTransferNotification(
        requestId: String,
        incomingNotification: Notification,
    ): Boolean = synchronized(notificationLifecycleLock) {

        val service = foregroundService ?: return@synchronized false
        publishServiceNotification(
            service = service,
            notification = incomingNotification,
        )
        displayedIncomingRequestId = requestId
        true

    }

    /**
     * 审批、超时或回到界面时恢复最近持续通知，不调用 cancel 移除系统必须保留的前台通知。
     *
     * @param requestId 要撤下的原始审批标识；旧请求清理不能覆盖新请求的 CallStyle。
     */
    fun restoreServiceNotificationAfterApproval(
        requestId: String,
    ) {

        synchronized(notificationLifecycleLock) {

            if (displayedIncomingRequestId != requestId) return@synchronized
            val service = foregroundService ?: return@synchronized
            val serviceNotification = latestServiceNotification ?: return@synchronized
            publishServiceNotification(
                service = service,
                notification = serviceNotification,
            )
            displayedIncomingRequestId = null

        }

    }

    /**
     * 保存最新持续状态；没有审批占用时立即更新，审批期间只更新恢复时使用的缓存。
     *
     * @param service 提交进度的当前服务实例；已解除关联或旧实例的更新被忽略。
     * @param serviceNotification 最新的状态、传输进度和停止入口通知。
     */
    fun updateServiceNotification(
        service: Service,
        serviceNotification: Notification,
    ) {

        synchronized(notificationLifecycleLock) {

            if (foregroundService !== service) return@synchronized
            latestServiceNotification = serviceNotification
            if (displayedIncomingRequestId == null) {

                publishServiceNotification(
                    service = service,
                    notification = serviceNotification,
                )

            }

        }

    }

    // Android 前台通知发布边界

    /**
     * 使用真实服务和固定标识发布前台通知，让系统将 CallStyle 关联至现有 connectedDevice 服务。
     *
     * @param service 当前关联的接收服务，生命周期锁保证发布过程中不能同时解除关联。
     * @param notification 要展示的审批或持续通知，不创建全屏入口也不改变服务类型。
     */
    private fun publishServiceNotification(
        service: Service,
        notification: Notification,
    ) {

        if (Build.VERSION.SDK_INT >= 29) {

            service.startForeground(
                TRANSFER_SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )

        } else {

            service.startForeground(
                TRANSFER_SERVICE_NOTIFICATION_ID,
                notification,
            )

        }

    }

}
