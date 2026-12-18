package com.baidaidai.nativesend.data.transfer.gateway

import android.content.Context
import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.data.transfer.network.NetworkEngine
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

@Singleton
class TransferGatewayImpl @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope applicationScope: CoroutineScope,
) : TransferGateway {
    private val networkEngine =
        NetworkEngine(
            context = context,
            applicationScope = applicationScope,
        )

    override fun observeTransferState() = networkEngine.state

    override fun observeReceivedFiles() = networkEngine.receivedFiles

    override suspend fun start(settings: AppSettings) = networkEngine.start(settings = settings)

    override fun stop() = networkEngine.stop()

    override fun syncSettings(settings: AppSettings) = networkEngine.updateSettings(settings = settings)

    override fun refresh() = networkEngine.refresh()

    override suspend fun registerPeer(address: String) = catchingResult(
        mapError = { error ->
            TransferError(
                message = error.message ?: "连接失败，请检查地址和端口",
                cause = error,
            )
        },
        block = {
            networkEngine.registerPeer(address = address)
            Unit
        },
    )

    override suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String?,
    ) = networkEngine.send(
        peer = peer,
        files = files,
        pin = pin,
    )

    override fun respondToRequest(
        requestId: String,
        isAccepted: Boolean,
    ) = networkEngine.respond(
        requestId = requestId,
        accept = isAccepted,
    )

    override fun abortTransfer(transferId: String) = networkEngine.cancel(transferId = transferId)
}
