package com.baidaidai.nativesend.data.transfer.gateway

import android.content.Context
import android.net.ConnectivityManager
import com.baidaidai.nativesend.data.transfer.network.NetworkEngine
import com.baidaidai.nativesend.data.transfer.network.observeLocalIpAddress
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 将应用层传输契约映射到网络引擎门面，统一暴露状态、接收事件和领域结果。
 *
 * @property networkEngine 全应用共享的网络引擎，管理设备发现、传输会话和接收监听。
 * @param context 提供系统连接管理器，地址观察不依赖网络引擎是否启动。
 */
@Singleton
class TransferGatewayImpl @Inject constructor(
    private val networkEngine: NetworkEngine,
    @ApplicationContext context: Context,
) : TransferGateway {

    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)

    // 实时状态与独立事件流

    /**
     * 暴露引擎的共享传输状态，供页面和前台通知观察在线设备及传输进度。
     *
     * @return 网络引擎的只读 StateFlow，订阅后立即获得当前监听、设备、审批和逐文件进度快照。
     */
    override fun observeTransferState() = networkEngine.transferState

    /**
     * 仅在收集期间订阅物理局域网变化，不申请连接或绑定套接字。
     *
     * @return 本机局域网 IPv4 地址，断开时为 null，监听注册失败时返回传输错误。
     */
    override fun observeLocalIpAddress() = connectivityManager.observeLocalIpAddress()

    /**
     * 暴露文件提交完成事件，用于触发接收通知；不会重放历史传输状态。
     *
     * @return 消费已成功保存文件队列的事件流；订阅前尚未消费的完成事件会保留，已消费事件不重复分发。
     */
    override fun observeReceivedFiles() = networkEngine.receivedFileEvents

    /**
     * 暴露设备发现和接收等后台领域错误，由运行时协调器统一转发。
     *
     * @return 消费引擎后台领域错误队列的事件流，与实时传输状态和直接返回的操作结果分别处理。
     */
    override fun observeErrors() = networkEngine.transferErrors

    // 网络引擎生命周期与配置

    /**
     * 按当前设置启动本机接收监听和局域网设备发现，启动失败通过 Result 返回。
     *
     * @param settings 本次启动使用的设备名称、监听端口和接收保存策略。
     * @param shouldRestartCore 是否终止活动会话并重新建立网络资源，普通启动复用现有实例。
     * @return HTTP 监听启动结果；设备标识、端口或网络服务启动失败返回传输领域错误，并清理本次启动资源。
     */
    override suspend fun start(
        settings: AppSettings,
        shouldRestartCore: Boolean,
    ) = networkEngine.start(
        appSettings = settings,
        shouldRestartCore = shouldRestartCore,
    )

    /** 停止监听、设备发现和活动传输，并释放引擎持有的网络资源。 */
    override fun stop() = networkEngine.stop()

    /**
     * 将最新设置同步到引擎，使接收策略、设备名称和监听端口按需更新。
     *
     * @param settings 最新持久化偏好；接收策略立即同步，端口变化时调用方负责重启监听器，设备名称变化会刷新发现公告。
     */
    override fun syncSettings(
        settings: AppSettings
    ) = networkEngine.syncSettings(appSettings = settings)

    // 附近设备发现刷新

    /** 请求刷新本机网络地址和附近设备，并重新发布本机发现公告。 */
    override fun refresh() = networkEngine.refreshDiscoveredPeers()

    // 手动设备注册

    /**
     * 按用户提供的设备地址完成协议注册，将地址或连接失败作为传输领域错误返回。
     *
     * @param address 用户输入并移除首尾空白的设备 IP、主机名或 HTTP 地址，可包含监听端口。
     * @return 注册并更新设备发现列表的结果；地址无效或身份交换失败返回传输领域错误。
     */
    override suspend fun registerPeer(
        address: String
    ) = networkEngine.registerPeer(deviceAddress = address)

    // 发送批次与接收会话控制

    /**
     * 将目标设备、共享内容和可选 PIN 交给发送流程，直接返回该批次的领域结果。
     *
     * @param peer 本次接收设备，使用目标公告的 HTTP 监听端点。
     * @param files 按顺序协商及上传的完整共享项清单，至少有一项且每项字节长度非负。
     * @param pin 对端要求的可选接收 PIN，仅用于本批次的接收协商。
     * @param onSessionStarted 在 IO 线程登记等待记录后回调本地批次标识，供调用方汇总进度和取消。
     * @return 对端无需上传或全部文件成功时为 Ok；参数无效、拒绝、取消或上传失败时为传输领域错误。
     */
    override suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String?,
        onSessionStarted: (String) -> Unit,
    ) = networkEngine.sendFiles(
        targetPeer = peer,
        sharedFiles = files,
        receiverPin = pin,
        onSessionStarted = onSessionStarted,
    )

    /**
     * 将用户对待接收请求的选择交给接收流程，完成对应的审批等待。
     *
     * @param requestId 当前待审批接收会话标识，不是单文件记录标识；仅恢复对应请求。
     * @param isAccepted true 表示允许该批次继续上传，false 拒绝本次请求；重复确认不改变已经完成的决定。
     */
    override fun respondToRequest(
        requestId: String,
        isAccepted: Boolean,
    ) = networkEngine.respondToIncomingTransfer(
        requestId = requestId,
        isAccepted = isAccepted,
    )

    /**
     * 取消指定的传输会话，并请求清理对端和本地传输资源。
     *
     * @param transferId 本机会话或单文件记录标识，匹配后取消整批活动传输。
     */
    override fun abortTransfer(
        transferId: String
    ) = networkEngine.cancelTransfer(transferId = transferId)

}
