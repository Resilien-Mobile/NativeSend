package com.baidaidai.nativesend.domain.transfer.gateway

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface TransferGateway {
    fun observeTransferState(): StateFlow<TransferState>

    fun observeReceivedFiles(): Flow<TransferRecord>

    suspend fun start(settings: AppSettings)

    fun stop()

    fun syncSettings(settings: AppSettings)

    fun refresh()

    suspend fun registerPeer(address: String)

    suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
    )

    fun respondToRequest(
        requestId: String,
        isAccepted: Boolean,
    )

    fun abortTransfer(transferId: String)

    fun dismissError()
}
