package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

private const val MAX_RECENT_TRANSFER_RECORDS = 500

/** 原子维护设备、审批与传输记录，并单独发布接收完成和领域错误事件。 */
internal class LocalSendTransferStateStore(
    private val diagnostics: LocalSendDiagnostics,
) {

    // 可观察传输数据
    private val mutableTransferState = MutableStateFlow(value = TransferState())
    val transferState = mutableTransferState.asStateFlow()

    // 一次性事件
    private val receivedFileEventChannel = Channel<TransferRecord>(capacity = Channel.UNLIMITED)
    val receivedFileEvents = receivedFileEventChannel.receiveAsFlow()
    private val transferErrorChannel = Channel<TransferError>(capacity = Channel.UNLIMITED)
    val transferErrors = transferErrorChannel.receiveAsFlow()

    // 服务在线状态
    /**
     * 发布监听器已启动的信息，保留现有设备和文件记录。
     *
     * @param localIpAddress 已成功启动监听的本机地址，写入可观察状态供界面展示。
     * @param deviceFingerprint 本机随机标识，发布给上层以识别当前服务身份。
     */
    fun markServerStarted(
        localIpAddress: String,
        deviceFingerprint: String,
    ) {

        mutableTransferState.update { transferState ->

            transferState.copy(
                isRunning = true,
                localIp = localIpAddress,
                fingerprint = deviceFingerprint,
            )

        }

    }

    /** 清除在线设备和审批请求，并将仍在进行的记录标为取消。 */
    fun markServerStopped() {

        mutableTransferState.update { transferState ->

            val stoppedTransfers = transferState.transfers
                .take(n = MAX_RECENT_TRANSFER_RECORDS)
                .map { transferRecord ->

                    if (transferRecord.status.isTransferActive()) {

                        transferRecord.copy(status = TransferStatus.Cancelled)

                    } else {

                        transferRecord

                    }

                }
            transferState.copy(
                isRunning = false,
                peers = emptyList(),
                incoming = null,
                transfers = stoppedTransfers,
            )

        }

    }

    // 附近设备更新与消重
    /**
     * 更新本机地址并移除超过发现有效期的设备。
     *
     * @param localIpAddress 当前网络解析的本机地址，用于替换状态中旧地址。
     * @param currentTimeMillis 用于计算 lastSeen 有效期的当前时间；已超过发现时限的设备从列表移除。
     */
    fun refreshDiscoveredPeers(
        localIpAddress: String,
        currentTimeMillis: Long = System.currentTimeMillis(),
    ) {

        mutableTransferState.update { transferState ->

            transferState.copy(
                localIp = localIpAddress,
                peers = transferState.peers.filter { discoveredPeer ->

                    currentTimeMillis - discoveredPeer.lastSeen < LOCAL_SEND_PEER_EXPIRATION_MILLIS

                },
            )

        }

    }

    /**
     * 网络切换后清除旧网段的设备，避免继续向过期地址发起传输。
     *
     * @param localIpAddress 新网络对应的本机地址；更新地址的同时清空旧网络设备，不影响文件记录。
     */
    fun clearDiscoveredPeers(
        localIpAddress: String
    ) {

        mutableTransferState.update { transferState ->

            transferState.copy(
                localIp = localIpAddress,
                peers = emptyList(),
            )

        }

    }

    /**
     * 按设备标识与地址消重并刷新设备列表，忽略本机随机标识。
     *
     * @param discoveredPeer 新发现或注册成功的设备；同 ID 或同 IP/端口的旧条目被替换，并按名称重新排序。
     */
    fun rememberDiscoveredPeer(
        discoveredPeer: Peer,
    ) {

        mutableTransferState.update { transferState ->

            if (transferState.fingerprint.isNotBlank() && discoveredPeer.fingerprint == transferState.fingerprint) {

                return@update transferState

            }

            transferState.copy(
                peers = (
                    transferState.peers.filterNot { existingPeer ->

                        existingPeer.id == discoveredPeer.id ||
                            (existingPeer.ip == discoveredPeer.ip && existingPeer.port == discoveredPeer.port)

                    } + discoveredPeer
                    ).sortedWith(
                    comparator = compareBy(String.CASE_INSENSITIVE_ORDER) { discoveredPeer ->

                        discoveredPeer.alias

                    },
                ),
            )

        }

    }

    // 接收审批请求
    /**
     * 向界面发布当前需要用户确认的接收请求。
     *
     * @param incomingRequest 当前等待确认的接收请求，替换状态中的审批展示数据，未直接作出接收决定。
     */
    fun publishIncomingTransferRequest(
        incomingRequest: IncomingRequest
    ) {

        diagnostics.recordEvent(message = "等待接收确认 · ${incomingRequest.files.size} 个项目")
        mutableTransferState.update { transferState ->

            transferState.copy(incoming = incomingRequest)

        }

    }

    /**
     * 仅清除指定请求的审批展示，避免旧请求结束时覆盖新请求。
     *
     * @param requestId 已结束审批的会话 ID，仅与当前请求相同时清空，避免旧请求清理覆盖新的审批。
     */
    fun clearIncomingTransferRequest(
        requestId: String
    ) {

        mutableTransferState.update { transferState ->

            transferState.copy(incoming = transferState.incoming?.takeUnless {

                it.id == requestId

            })

        }

    }

    // 批次登记与逐文件进度
    /**
     * 一次发布同一批次的等待记录，保留对端快照和原有的最新记录优先顺序。
     * 先构造不可变快照再更新，避免状态重试时更改创建时间或暴露只登记了一半的批次。
     *
     * @param sessionId 本地收发会话 ID，与文件 ID 共同定位单条记录。
     * @param peer 传输对端，记录其名称、平台和设备形态供通知使用。
     * @param direction 本机参与该批次的方向。
     * @param sharedFiles 已通过协商或发送前校验的清单。活动批次保留全部文件，结束后再限制历史记录数量。
     */
    fun addWaitingTransferRecords(
        sessionId: String,
        peer: Peer,
        direction: Direction,
        sharedFiles: Collection<SharedFile>,
    ) {

        val waitingRecords = sharedFiles
            .map { sharedFile ->

                TransferRecord(
                    id = "$sessionId:${sharedFile.id}",
                    fileName = sharedFile.name,
                    peerName = peer.alias,
                    peerDevicePlatform = peer.devicePlatform,
                    peerDeviceType = peer.deviceType,
                    direction = direction,
                    totalBytes = sharedFile.size,
                    mimeType = sharedFile.mimeType,
                )

            }
            .asReversed()
        mutableTransferState.update { transferState ->

            // 接收确认与首批进度原子交接，避免界面短暂看不到请求和记录而误判为取消。
            transferState.copy(
                incoming = transferState.incoming?.takeUnless { request ->

                    direction == Direction.Receive && request.id == sessionId

                },
                transfers = waitingRecords + transferState.transfers,
            )

        }

    }

    /**
     * 将指定文件标为正在传输，保留已经记录的字节进度。
     *
     * @param transferRecordId 要进入 Transferring 的单文件记录 ID，其他字段及其他文件状态保持原值。
     */
    fun markFileTransferring(
        transferRecordId: String
    ) {

        updateFileTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

            transferRecord.copy(status = TransferStatus.Transferring)

        }

    }

    /**
     * 更新单个文件已经成功写入传输通道或目标文件的字节数。
     *
     * @param transferRecordId 实际完成通道写入或目标写入的文件记录 ID。
     * @param transferredBytes 已累计成功写入的字节数，由调用方按流复制进度提供；此处不推断完成状态。
     */
    fun updateTransferredBytes(
        transferRecordId: String,
        transferredBytes: Long,
    ) {

        updateFileTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

            transferRecord.copy(transferredBytes = transferredBytes)

        }

    }

    /**
     * 标记发送文件完成，并将进度设为声明文件大小。
     *
     * @param transferRecordId 已取得成功响应的发送文件记录 ID。
     * @param totalBytes 该文件协商的声明大小，作为完成后的已传字节数。
     */
    fun markSentFileCompleted(
        transferRecordId: String,
        totalBytes: Long,
    ) {

        updateFileTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

            transferRecord.copy(
                status = TransferStatus.Completed,
                transferredBytes = totalBytes,
            )

        }

    }

    /**
     * 标记接收方未选择的文件，不影响同批次其余文件。
     *
     * @param transferRecordId 接收方未接受的文件记录 ID，仅更新这一文件。
     * @param rejectionMessage 写入该记录 error 字段的拒绝原因，供文件状态展示。
     */
    fun markFileRejected(
        transferRecordId: String,
        rejectionMessage: String,
    ) {

        updateFileTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

            transferRecord.copy(
                status = TransferStatus.Rejected,
                error = rejectionMessage,
            )

        }

    }

    /**
     * 结束中断的接收文件记录，用户或请求协程取消时无需伪造错误消息。
     *
     * @param transferRecordId 保存中断的文件记录 ID。
     * @param failure 真实的写入失败；为 null 时表示取消，记录中不保留错误消息。
     */
    fun finishInterruptedReceive(
        transferRecordId: String,
        failure: TransferError? = null,
    ) {

        updateFileTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

            transferRecord.copy(
                status = if (failure == null) TransferStatus.Cancelled else TransferStatus.Failed,
                error = failure?.message,
            )

        }

    }

    // 批次结束与接收完成
    /**
     * 更新指定会话中尚未结束的文件，已经完成或拒绝的记录保持原结果。
     *
     * @param sessionId 记录 ID 冒号前的批次前缀，仅匹配该会话中 Waiting 或 Transferring 的记录。
     * @param finalStatus 批次退出时采用的结束状态，调用方按拒绝、取消或失败选择。
     * @param failureMessage 写入非取消记录的可选原因；Cancelled 状态始终清空错误说明。
     */
    fun finishActiveSessionTransfers(
        sessionId: String,
        finalStatus: TransferStatus,
        failureMessage: String? = null,
    ) {

        mutableTransferState.update { transferState ->

            val updatedTransfers = transferState.transfers.map { transferRecord ->

                if (transferRecord.sessionId == sessionId && transferRecord.status.isTransferActive()) {

                    transferRecord.copy(
                        status = finalStatus,
                        error = if (finalStatus == TransferStatus.Cancelled) null else failureMessage,
                    )

                } else {

                    transferRecord

                }

            }
            transferState.copy(transfers = updatedTransfers.limitTransferHistory())

        }

    }

    /**
     * 在文件已提交保存后替换记录，并发送一次接收完成事件供通知订阅。
     *
     * @param completedTransferRecord 文件已经提交到存储的完成记录；替换同 ID 记录后排队一次接收事件，调用方负责防止重复发布。
     */
    fun publishReceivedFile(
        completedTransferRecord: TransferRecord
    ) {

        // 存储提交不可撤回，即便此时整批刚被取消，这一份已保存的文件仍应通知用户。
        updateFileTransferRecord(
            transferRecordId = completedTransferRecord.id,
            requiresActiveTransfer = false,
        ) {

            completedTransferRecord

        }
        receivedFileEventChannel.trySend(element = completedTransferRecord)

    }

    /**
     * 为接收完成记录保留原始创建时间；记录尚不存在时使用当前时间。
     *
     * @param transferRecordId 要保留创建时间的单文件记录 ID。
     * @return 匹配记录原始 createdAt；记录已不存在时返回当前毫秒时间。
     */
    fun findTransferCreationTime(
        transferRecordId: String
    ): Long =
        transferState.value.transfers
            .firstOrNull {

                it.id == transferRecordId

            }
            ?.createdAt ?: System.currentTimeMillis()

    // 独立领域错误事件
    /**
     * 独立排队后台领域失败，避免将错误塞入可观察数据状态。
     *
     * @param transferError 后台产生的领域失败，进入独立事件队列供上层收集，不写入可观察状态。
     */
    fun reportTransferError(
        transferError: TransferError
    ) {

        diagnostics.recordFailure(
            operation = if (transferError.title == "设备发现失败") "设备发现失败" else "传输服务异常",
            error = transferError,
        )
        transferErrorChannel.trySend(element = transferError)

    }

    // 记录原子变换
    /**
     * 默认只允许更新未结束的记录，避免迟到的网络进度和回调将已取消的文件恢复成传输中。
     *
     * @param transferRecordId 要原子替换的稳定单文件记录 ID，找不到时状态中的记录保持原样。
     * @param requiresActiveTransfer 仅在接收目标已提交时传 false，允许保存结果覆盖同步发生的批次取消。
     * @param transformMatchingRecord 仅接收匹配项并返回新记录；MutableStateFlow 可能重试更新，回调必须无外部副作用。
     */
    private fun updateFileTransferRecord(
        transferRecordId: String,
        requiresActiveTransfer: Boolean = true,
        transformMatchingRecord: (TransferRecord) -> TransferRecord,
    ) {

        mutableTransferState.update { transferState ->

            val recordIndex = transferState.transfers.indexOfFirst { transferRecord ->

                transferRecord.id == transferRecordId &&
                    (!requiresActiveTransfer || transferRecord.status.isTransferActive())

            }
            if (recordIndex < 0) return@update transferState

            // 字节进度不会结束批次，只有文件进入终态时才需要重新裁剪历史。
            val updatedRecord = transformMatchingRecord(transferState.transfers[recordIndex])
            val updatedTransfers = transferState.transfers.toMutableList()
            updatedTransfers[recordIndex] = updatedRecord
            transferState.copy(
                transfers = if (updatedRecord.status.isTransferActive()) {

                    updatedTransfers

                } else {

                    updatedTransfers.limitTransferHistory()

                },
            )

        }

    }

    /**
     * 最新记录之外，保留尚有文件在等待或传输的整个批次。
     * 同一批中先完成的文件也要计入已传字节，不能因新会话插入而丢失。
     *
     * @return 按原顺序排列的最近记录及所有活动批次的记录。
     */
    private fun List<TransferRecord>.limitTransferHistory(): List<TransferRecord> {

        if (size <= MAX_RECENT_TRANSFER_RECORDS) return this

        val activeSessionIds = mapNotNullTo(destination = mutableSetOf()) { transferRecord ->

            if (transferRecord.status.isTransferActive()) transferRecord.sessionId else null

        }
        return filterIndexed { index, transferRecord ->

            index < MAX_RECENT_TRANSFER_RECORDS || transferRecord.sessionId in activeSessionIds

        }

    }

}
