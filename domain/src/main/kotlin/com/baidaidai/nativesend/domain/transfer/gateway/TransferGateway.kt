package com.baidaidai.nativesend.domain.transfer.gateway

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.github.michaelbull.result.Result
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface TransferGateway {
    fun observeTransferState(): StateFlow<TransferState>

    fun observeReceivedFiles(): Flow<TransferRecord>

    fun observeErrors(): Flow<TransferError>

    suspend fun start(settings: AppSettings): Result<Unit, TransferError>

    fun stop()

    fun syncSettings(settings: AppSettings)

    fun refresh()

    suspend fun registerPeer(address: String): Result<Unit, TransferError>

    suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
    ): Result<Unit, TransferError>

    fun respondToRequest(
        requestId: String,
        isAccepted: Boolean,
    )

    fun abortTransfer(transferId: String)
}
