package com.baidaidai.nativesend.domain.notification.gateway

import com.baidaidai.nativesend.domain.transfer.model.TransferRecord

interface NotificationGateway {
    fun canPostReceiveNotifications(): Boolean

    fun postReceivedFileNotification(record: TransferRecord): Boolean

    companion object {
        const val RECEIVE_CHANNEL_ID = "received_files"
        const val RECEIVED_TRANSFER_ID = "received_transfer_id"
    }
}
