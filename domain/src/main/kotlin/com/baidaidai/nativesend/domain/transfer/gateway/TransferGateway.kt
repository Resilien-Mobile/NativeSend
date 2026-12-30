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

/** 向应用层提供局域网设备发现、收发会话与独立领域错误流。 */
interface TransferGateway {

    // 传输状态与独立事件流

    /**
     * 观察接收监听器、附近设备、待审批请求和逐文件进度快照。
     *
     * @return 持有最新传输快照的状态流；新订阅者立即获得当前值。
     */
    fun observeTransferState(): StateFlow<TransferState>

    /**
     * 观察接收文件提交成功后的单次事件，供系统通知使用。
     *
     * @return 已成功保存的接收文件事件流，每个事件携带文件最终 URI 和内容类型。
     */
    fun observeReceivedFiles(): Flow<TransferRecord>

    /**
     * 观察设备发现、接收和后台传输的领域错误事件。
     *
     * @return 与传输状态分离的领域错误流，供应用层转发到用户确认弹窗。
     */
    fun observeErrors(): Flow<TransferError>

    // 接收监听器生命周期与配置

    /**
     * 按当前偏好启动接收监听器及附近设备发现，返回实际启动结果。
     *
     * @param settings 启动本机监听器、设备公告及接收审批策略使用的完整偏好快照。
     * @return 启动结果；监听端口、证书或网络资源无法建立时返回传输领域错误。
     */
    suspend fun start(
        settings: AppSettings
    ): Result<Unit, TransferError>

    /** 终止监听器与发现任务，并清理仍在运行的传输会话。 */
    fun stop()

    /**
     * 同步传输运行配置与接收策略，必要时重新建立监听器。
     *
     * @param settings 最新的设备名称、端口、接收开关与保存策略；后续协商应使用该配置。
     */
    fun syncSettings(
        settings: AppSettings
    )

    // 附近设备发现与手动注册

    /** 清理失效设备并重新公告本机、发现附近接收端。 */
    fun refresh()

    /**
     * 向指定地址交换设备信息并登记可用对端。
     *
     * @param address 用户输入并完成首尾空白清理的设备地址，可携带协议及端口。
     * @return 身份信息交换和设备登记结果；地址无效或连接失败时返回传输领域错误。
     */
    suspend fun registerPeer(
        address: String
    ): Result<Unit, TransferError>

    // 发送批次与接收会话控制

    /**
     * 向目标设备申请接收并发送本批文件，返回整个批次的领域结果。
     *
     * @param peer 本次发送的目标设备，包含连接地址与证书标识。
     * @param files 已解析的文件或文字内容，按批次进行接收协商。
     * @param pin 接收设备要求的可选校验码。
     * @return 接收协商与上传的批次结果；拒绝、取消、身份校验或传输失败时返回传输领域错误。
     */
    suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
    ): Result<Unit, TransferError>

    /**
     * 按接收请求标识提交接受或拒绝结果，唤醒等待审批的会话。
     *
     * @param requestId 待用户审批的接收会话标识；不得使用单文件记录标识代替。
     * @param isAccepted 是否允许该批次继续接收；false 会拒绝本次协商。
     */
    fun respondToRequest(
        requestId: String,
        isAccepted: Boolean,
    )

    /**
     * 按单文件传输记录标识找到所属会话并请求取消。
     *
     * @param transferId 本机单文件传输记录标识；取消会关闭该记录所属会话内仍在运行的收发。
     */
    fun abortTransfer(
        transferId: String
    )

}
