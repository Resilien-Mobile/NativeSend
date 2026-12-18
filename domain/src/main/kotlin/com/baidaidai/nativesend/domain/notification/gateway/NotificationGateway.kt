package com.baidaidai.nativesend.domain.notification.gateway

import com.baidaidai.nativesend.domain.notification.error.NotificationError
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.github.michaelbull.result.Result

interface NotificationGateway {
    fun canPostReceiveNotifications(): Result<Boolean, NotificationError>

    fun postReceivedFileNotification(record: TransferRecord): Result<Boolean, NotificationError>

    companion object {
        const val RECEIVE_CHANNEL_ID = "received_files"
    }
}
