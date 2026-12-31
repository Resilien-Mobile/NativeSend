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
     * 获取接收监听器、附近设备、待审批请求和逐文件进度的实时快照。订阅和取消订阅都不会改变监听器生命周期。
     *
     * ```kotlin
     * val nearbyPeers = transferGateway
     *     .observeTransferState()
     *     .value
     *     .peers
     * ```
     *
     * @return 持有最新 [TransferState] 的只读状态流，新订阅者立即获得当前值。
     */
    fun observeTransferState(): StateFlow<TransferState>

    /**
     * 在订阅期间观察本机 Wi-Fi 或以太网的 IPv4 地址，不依赖接收监听器，不改变默认路由。
     *
     * ```kotlin
     * val localIpAddresses = transferGateway.observeLocalIpAddress()
     * ```
     *
     * @return 有可用地址时返回该地址，没有时返回 null。无法注册网络监听时返回 [TransferError]。
     */
    fun observeLocalIpAddress(): Flow<Result<String?, TransferError>>

    /**
     * 观察文件成功保存后的单次事件。由运行时协调器统一消费，再分发给前台和通知。
     * 额外收集者会分走事件，可能导致操作提示或完成通知缺失。
     *
     * ```kotlin
     * val receivedFiles = transferGateway.observeReceivedFiles()
     * ```
     *
     * @return 每个事件仅交给一个收集者的接收记录流，记录包含最终 URI 和内容类型。
     */
    fun observeReceivedFiles(): Flow<TransferRecord>

    /**
     * 接收设备发现、后台收发和资源释放过程中产生的错误。由运行时协调器集中收集并转交界面。
     *
     * ```kotlin
     * val transferErrors = transferGateway.observeErrors()
     * ```
     *
     * @return 每个错误仅交给一个收集者的事件流。主动调用的结果由相应操作直接返回。
     */
    fun observeErrors(): Flow<TransferError>

    // 接收监听器生命周期与配置

    /**
     * 按偏好启动局域网监听器并安排设备发现。已有监听器时复用当前实例，需要更换端口时应先调用 [stop]。
     * 局部的设备发现故障通过 [observeErrors] 上报。
     *
     * ```kotlin
     * val startupResult = transferGateway.start(settings = appSettings)
     * ```
     *
     * @param settings 本轮监听使用的设备公告、端口及收发策略快照。
     * @param shouldRestartCore 用户确认强制重启时为 true，先取消当前会话并释放监听和发现资源。
     * @return 监听器启动或已在运行时成功，设备标识读取、端口绑定等启动失败返回 [TransferError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend fun start(
        settings: AppSettings,
        shouldRestartCore: Boolean = false,
    ): Result<Unit, TransferError>

    /**
     * 停止监听与设备发现，取消仍在运行的传输会话并释放连接。资源释放失败通过 [observeErrors] 上报。
     *
     * ```kotlin
     * transferGateway.stop()
     * ```
     */
    fun stop()

    /**
     * 更新运行时公告和收发策略。关闭接收会拒绝待审批请求，开启自动保存会同意仍待审批的请求。
     * 此操作不会重新绑定端口，换端口时由运行时协调器串行执行 [stop] 和 [start]。
     *
     * ```kotlin
     * transferGateway.syncSettings(settings = appSettings)
     * ```
     *
     * @param settings 最新配置快照，设备名称变化时会触发发现信息刷新。
     */
    fun syncSettings(
        settings: AppSettings
    )

    // 附近设备发现与手动注册

    /**
     * 刷新本机地址、清理失效设备并重新公告在线状态。附近设备列表通过 [observeTransferState] 持续更新。
     *
     * ```kotlin
     * transferGateway.refresh()
     * ```
     */
    fun refresh()

    /**
     * 与指定地址交换设备信息，发现新的对端后更新 [observeTransferState] 中的附近设备列表。
     *
     * ```kotlin
     * val registrationResult = transferGateway.registerPeer(address = "192.168.1.10:53317")
     * ```
     *
     * @param address 已去除首尾空白的 IP 或主机名，可携带协议和端口。
     * @return 完成设备信息交换时返回 `Ok(Unit)`。地址无效、连接或身份校验失败时返回 [TransferError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播。
     */
    suspend fun registerPeer(
        address: String
    ): Result<Unit, TransferError>

    // 发送批次与接收会话控制

    /**
     * 确认目标设备身份并协商接收，依次上传对端接受的文件。对端已在协商阶段接收完整内容时跳过上传。
     * 部分文件被拒绝时仍会发送获准的文件，单项结果通过 [observeTransferState] 查看。
     *
     * ```kotlin
     * val sendResult = transferGateway.send(
     *     peer = selectedPeer,
     *     files = selectedFiles,
     *     pin = receiverPin,
     * )
     * ```
     *
     * @param peer 本次发送的目标设备，包含目标 HTTP 监听地址和端口。
     * @param files 非空的共享项列表。每项应具有可读内容和已知的非负字节长度。
     * @param pin 接收端要求的可选校验码，未启用时传 null。
     * @param onSessionStarted 等待记录发布后、首次协商前，在工作线程回调一次本机会话标识。
     * 可用它筛选 [TransferRecord.sessionId] 或调用 [abortTransfer]。未创建会话时不会回调。
     * @return 所有共享项均已接收时返回 `Ok(Unit)`。校验失败、部分或全部拒绝、用户取消或上传失败时返回 [TransferError]。
     * @throws kotlinx.coroutines.CancellationException 调用协程被取消时向上传播，区别于用户主动调用 [abortTransfer]。
     */
    suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
        onSessionStarted: (String) -> Unit = {},
    ): Result<Unit, TransferError>

    /**
     * 将接收决定提交给等待审批的会话。只有第一次有效决定生效，过期或重复操作不会影响其他请求。
     *
     * ```kotlin
     * transferGateway.respondToRequest(
     *     requestId = incomingRequest.id,
     *     isAccepted = true,
     * )
     * ```
     *
     * @param requestId 待审批的接收会话标识，来自当前 [TransferState.incoming]。
     * @param isAccepted 同意接收整批内容时传 true，拒绝本次协商时传 false。
     */
    fun respondToRequest(
        requestId: String,
        isAccepted: Boolean,
    )

    /**
     * 按本机会话或单文件记录标识取消整个收发会话。找不到活动会话时忽略，已经完成的文件保持原状。
     *
     * ```kotlin
     * transferGateway.abortTransfer(transferId = transferRecord.id)
     * ```
     *
     * @param transferId 本机 [TransferRecord.sessionId] 或单文件 [TransferRecord.id]。
     */
    fun abortTransfer(
        transferId: String
    )

}
