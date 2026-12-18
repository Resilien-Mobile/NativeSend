package com.baidaidai.nativesend.domain.transfer.model

import com.baidaidai.nativesend.domain.file.error.FileError
import com.baidaidai.nativesend.domain.peer.model.Peer
import java.util.UUID

enum class Direction {
    Send,
    Receive,
}

enum class TransferStatus {
    Waiting,
    Transferring,
    Completed,
    Rejected,
    Cancelled,
    Failed,
}

data class SharedFile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val size: Long,
    val mimeType: String = "application/octet-stream",
    val uri: String? = null,
    val text: String? = null,
)

data class TransferRecord(
    val id: String,
    val fileName: String,
    val peerName: String,
    val direction: Direction,
    val totalBytes: Long,
    val transferredBytes: Long = 0,
    val status: TransferStatus = TransferStatus.Waiting,
    val createdAt: Long = System.currentTimeMillis(),
    val uri: String? = null,
    val mimeType: String = "application/octet-stream",
    val error: String? = null,
) {
    val progress: Float
        get() =
            when {
                totalBytes > 0 ->
                    (transferredBytes.toFloat() / totalBytes).coerceIn(
                        minimumValue = 0f,
                        maximumValue = 1f,
                    )
                status == TransferStatus.Completed -> 1f
                else -> 0f
            }
}

data class IncomingRequest(
    val id: String,
    val peer: Peer,
    val files: List<SharedFile>,
)

data class TransferState(
    val isRunning: Boolean = false,
    val localIp: String = "",
    val fingerprint: String = "",
    val peers: List<Peer> = emptyList(),
    val incoming: IncomingRequest? = null,
    val transfers: List<TransferRecord> = emptyList(),
    val error: String? = null,
)

data class FileSelectionResult(
    val files: List<SharedFile>,
    val errors: List<FileError> = emptyList(),
)
