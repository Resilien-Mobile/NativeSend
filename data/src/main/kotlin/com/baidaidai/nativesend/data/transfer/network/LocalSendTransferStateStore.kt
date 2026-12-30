package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** 原子维护设备、审批与传输记录，并单独发布接收完成和领域错误事件。 */
internal class LocalSendTransferStateStore {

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
     * @param certificateFingerprint 本机证书指纹，发布给上层以识别当前服务身份。
     */
    fun markServerStarted(
        localIpAddress: String,
        certificateFingerprint: String,
    ) {

        mutableTransferState.update { transferState ->

            transferState.copy(
                isRunning = true,
                localIp = localIpAddress,
                fingerprint = certificateFingerprint,
            )

        }

    }

    /** 清除在线设备和审批请求，并将仍在进行的记录标为取消。 */
    fun markServerStopped() {

        mutableTransferState.update { transferState ->

            transferState.copy(
                isRunning = false,
                peers = emptyList(),
                incoming = null,
                transfers = transferState.transfers.map { transferRecord ->

                    if (transferRecord.status.isTransferActive()) {

                        transferRecord.copy(status = TransferStatus.Cancelled)

                    } else {

                        transferRecord

                    }

                },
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
     * 按设备标识与地址消重并刷新设备列表，忽略本机证书指纹。
     *
     * @param discoveredPeer 新发现或注册成功的设备；同 ID 或同 IP/端口的旧条目被替换，并按名称重新排序。
     * @param localCertificateFingerprint 已规范化的本机指纹，与对端指纹相同则忽略，防止把自身加入列表。
     */
    fun rememberDiscoveredPeer(
        discoveredPeer: Peer,
        localCertificateFingerprint: String,
    ) {

        if (normalizedFingerprint(value = discoveredPeer.fingerprint) == localCertificateFingerprint) return
        mutableTransferState.update { transferState ->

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

    // 逐文件记录与进度
    /**
     * 将新记录放到列表前方，并将内存记录数量限制为 500 条。
     *
     * @param transferRecord 刚创建的文件等待记录，插入列表首部；超出 500 条时丢弃末尾旧记录。
     */
    fun addTransferRecord(
        transferRecord: TransferRecord
    ) {

        mutableTransferState.update { transferState ->

            transferState.copy(transfers = (listOf(transferRecord) + transferState.transfers).take(n = 500))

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

        transformTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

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

        transformTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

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

        transformTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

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

        transformTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

            transferRecord.copy(
                status = TransferStatus.Rejected,
                error = rejectionMessage,
            )

        }

    }

    /**
     * 为单个接收文件设置失败或取消状态，并保留可显示的失败原因。
     *
     * @param transferRecordId 写入失败的单文件记录 ID。
     * @param isCancelled true 使用 Cancelled 并清空错误文案，false 使用 Failed 并保留失败原因。
     * @param failureMessage 非用户取消时写入记录的失败说明，不在此方法发布独立错误事件。
     */
    fun markReceivedFileFailed(
        transferRecordId: String,
        isCancelled: Boolean,
        failureMessage: String,
    ) {

        transformTransferRecord(transferRecordId = transferRecordId) { transferRecord ->

            transferRecord.copy(
                status = if (isCancelled) TransferStatus.Cancelled else TransferStatus.Failed,
                error = if (isCancelled) null else failureMessage,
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

            transferState.copy(
                transfers = transferState.transfers.map { transferRecord ->

                    if (transferRecord.id.startsWith(prefix = "$sessionId:") && transferRecord.status.isTransferActive()) {

                        transferRecord.copy(
                            status = finalStatus,
                            error = if (finalStatus == TransferStatus.Cancelled) null else failureMessage,
                        )

                    } else {

                        transferRecord

                    }

                },
            )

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

        transformTransferRecord(transferRecordId = completedTransferRecord.id) {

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

        transferErrorChannel.trySend(element = transferError)

    }

    // 记录原子变换
    /**
     * 按稳定记录 ID 原子替换一条记录，转换器只接触目标文件的记录。
     *
     * @param transferRecordId 要原子替换的稳定单文件记录 ID，找不到时状态中的记录保持原样。
     * @param transformMatchingRecord 仅接收匹配项并返回新记录；MutableStateFlow 可能重试更新，回调必须无外部副作用。
     */
    private fun transformTransferRecord(
        transferRecordId: String,
        transformMatchingRecord: (TransferRecord) -> TransferRecord,
    ) {

        mutableTransferState.update { transferState ->

            transferState.copy(
                transfers = transferState.transfers.map { transferRecord ->

                    if (transferRecord.id == transferRecordId) {

                        transformMatchingRecord(transferRecord)

                    } else {

                        transferRecord

                    }

                },
            )

        }

    }

}
