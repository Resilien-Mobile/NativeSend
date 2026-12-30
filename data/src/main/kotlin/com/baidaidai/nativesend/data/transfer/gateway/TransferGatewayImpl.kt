package com.baidaidai.nativesend.data.transfer.gateway

import android.content.Context
import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.data.transfer.network.NetworkEngine
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.gateway.TransferGateway
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope

/**
 * 将应用层传输契约映射到网络引擎门面，统一暴露状态、接收事件和领域结果。
 *
 * @param context 供网络引擎访问系统网络、身份存储和共享内容的应用级 Context。
 * @param applicationScope 承载网络引擎及其设备发现、过期会话回收和远端取消清理的进程级作用域。
 */
@Singleton
class TransferGatewayImpl @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope applicationScope: CoroutineScope,
) : TransferGateway {

    // 唯一网络引擎实例
    private val networkEngine =
        NetworkEngine(
            context = context,
            applicationScope = applicationScope,
        )

    // 实时状态与独立事件流

    /**
     * 暴露引擎的共享传输状态，供页面和前台通知观察在线设备及传输进度。
     *
     * @return 网络引擎的只读 StateFlow，订阅后立即获得当前监听、设备、审批和逐文件进度快照。
     */
    override fun observeTransferState() = networkEngine.transferState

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
     * @param settings 本次启动使用的设备名称、监听端口和接收保存策略；已运行的监听器不会重复创建。
     * @return HTTPS 监听启动结果；证书、端口或网络服务启动失败返回传输领域错误，并清理本次启动资源。
     */
    override suspend fun start(
        settings: AppSettings
    ) = networkEngine.start(appSettings = settings)

    /** 停止监听、设备发现和活动传输，并释放引擎持有的网络资源。 */
    override fun stop() = networkEngine.stop()

    /**
     * 将最新设置同步到引擎，使接收策略、设备名称和监听端口按需更新。
     *
     * @param settings 最新持久化偏好；接收策略立即同步，监听端口变化会重启服务，设备名称变化会刷新发现公告。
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
     * @param address 用户输入并移除首尾空白的设备 IP、主机名或 HTTP/HTTPS 地址，可包含监听端口。
     * @return 注册并更新设备发现列表的结果；地址无效或身份交换失败返回传输领域错误。
     */
    override suspend fun registerPeer(
        address: String
    ) = networkEngine.registerPeer(deviceAddress = address)

    // 发送批次与接收会话控制

    /**
     * 将目标设备、共享内容和可选 PIN 交给发送流程，直接返回该批次的领域结果。
     *
     * @param peer 本次接收设备，包含连接端点及预期证书指纹；缺少 HTTPS 指纹时由发送器先确认身份。
     * @param files 按顺序协商及上传的完整共享项清单，至少有一项且每项字节长度非负。
     * @param pin 对端要求的可选接收 PIN，仅用于本批次的接收协商。
     * @return 对端无需上传或全部文件成功时为 Ok；参数无效、拒绝、取消或上传失败时为传输领域错误。
     */
    override suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String?,
    ) = networkEngine.sendFiles(
        targetPeer = peer,
        sharedFiles = files,
        receiverPin = pin,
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
     * 取消指定文件所属的传输会话，并请求清理对端和本地传输资源。
     *
     * @param transferId 本机单文件传输记录标识；发送器和接收器分别尝试定位所属批次，匹配后取消整批活动传输。
     */
    override fun abortTransfer(
        transferId: String
    ) = networkEngine.cancelTransfer(transferId = transferId)

}
