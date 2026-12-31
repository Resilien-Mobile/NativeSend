package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import com.baidaidai.nativesend.core.di.ApplicationScope
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.map
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 组合网络组件并管理整体启停；发现、协议、发送和接收逻辑分别由专属组件负责。
 *
 * @param context 供身份存储、系统网络服务和内容解析使用的应用 Context，生命周期覆盖整个网络引擎。
 * @param applicationScope 承载发现会话、超时回收和远端取消等应用级任务。
 * @property diagnostics 同一监听周期内发现、注册与文件收发共用的诊断记录入口。
 * @param networkAdapter 设备发现与 HTTP 传输共用的局域网适配器。
 */
@Singleton
class NetworkEngine @Inject internal constructor(
    @ApplicationContext context: Context,
    @ApplicationScope applicationScope: CoroutineScope,
    networkAdapter: LocalSendNetworkAdapter,
    private val diagnostics: LocalSendDiagnostics,
) {

    // 本机配置与生命周期
    @Volatile private var appSettings = AppSettings()
    // 序列化监听器的创建、所有权移交和关闭，防止旧启动的清理误关新实例。
    private val engineLifecycleLock = Any()
    private val localDeviceFingerprint by lazy {

        getOrCreateLocalDeviceFingerprint(context = context)

    }
    private var httpServer: KtorLocalSendServer? = null

    // 协议与共享传输数据
    private val transferStateStore = LocalSendTransferStateStore(diagnostics = diagnostics)
    private val protocolCodec = LocalSendProtocolCodec(
        loadAppSettings = {

            appSettings

        },
        loadLocalDeviceFingerprint = { localDeviceFingerprint },
    )
    private val httpTransport = LocalSendHttpTransport(
        protocolCodec = protocolCodec,
        networkAdapter = networkAdapter,
    )
    private val networkAddressResolver = LocalNetworkAddressResolver(context = context)

    // 接收与发送职责
    private val incomingFileWriter = LocalSendIncomingFileWriter(
        receiveStorage = ReceiveStorage(context = context),
        transferStateStore = transferStateStore,
        loadAppSettings = {

            appSettings

        },
    )
    private val transferReceiver = LocalSendTransferReceiver(
        applicationScope = applicationScope,
        protocolCodec = protocolCodec,
        transferStateStore = transferStateStore,
        incomingFileWriter = incomingFileWriter,
        loadAppSettings = {

            appSettings

        },
    )
    private val transferSender = LocalSendTransferSender(
        diagnostics = diagnostics,
        context = context,
        applicationScope = applicationScope,
        protocolCodec = protocolCodec,
        httpTransport = httpTransport,
        transferStateStore = transferStateStore,
    )
    private val peerDiscovery = LocalSendPeerDiscovery(
        diagnostics = diagnostics,
        context = context,
        applicationScope = applicationScope,
        protocolCodec = protocolCodec,
        httpTransport = httpTransport,
        transferStateStore = transferStateStore,
        networkAddressResolver = networkAddressResolver,
        networkAdapter = networkAdapter,
    )
    private val requestRouter = LocalSendRequestRouter(
        diagnostics = diagnostics,
        protocolCodec = protocolCodec,
        transferReceiver = transferReceiver,
        transferStateStore = transferStateStore,
    )

    // 对外只读数据和独立事件
    val transferState = transferStateStore.transferState
    val receivedFileEvents = transferStateStore.receivedFileEvents
    val transferErrors = transferStateStore.transferErrors

    // 网络引擎启动与配置同步
    /**
     * 在 IO 调度器启动 HTTP 与发现服务；失败时只清理由本次启动创建的监听器。
     *
     * @param appSettings 本次启用的监听端口与收发策略。
     * @param shouldRestartCore 用户确认后强制替换现有监听器、设备发现和 HTTP 连接，其他调用保持幂等。
     * @return HTTP 监听成功并安排接收回收与设备发现时为 Ok，发现失败单独上报；监听启动失败时为 Err，并回滚本次资源。
     */
    suspend fun start(
        appSettings: AppSettings,
        shouldRestartCore: Boolean,
    ): Result<Unit, TransferError> {

        var createdHttpServer: KtorLocalSendServer? = null
        return try {

            catchingResult(
                mapError = { error ->

                    TransferError(
                        message = "无法启动局域网服务：${error.message ?: "请重新打开应用"}",
                        cause = error,
                    )

                },
            ) {

                withContext(context = Dispatchers.IO) {

                    synchronized(engineLifecycleLock) {

                        // 强制重启与普通启动共用同一个生命周期锁，避免新监听器误用旧连接。
                        if (shouldRestartCore) {

                            diagnostics.recordEvent(message = "用户请求强制重启核心")
                            stopNetworkServices()

                        }
                        this@NetworkEngine.appSettings = appSettings
                        if (httpServer != null) return@synchronized Ok(value = Unit)
                        val newHttpServer = createHttpServer(serverPort = appSettings.port)
                        createdHttpServer = newHttpServer
                        startNetworkServices(
                            newHttpServer = newHttpServer,
                            listenPort = appSettings.port,
                        )

                    }

                }

            }
                .flatten()
                .onOk {

                    createdHttpServer = null

                }
                .onErr { error ->

                    diagnostics.recordFailure(
                        operation = "局域网服务启动失败 · 端口 ${appSettings.port}",
                        error = error,
                    )

                }

        } finally {

            // 切回调用方线程时仍可能被取消，只回收尚未移交且仍为当前实例的监听器。
            createdHttpServer?.let { unclaimedServer ->

                synchronized(engineLifecycleLock) {

                    if (httpServer === unclaimedServer) stopNetworkServices()

                }

            }

        }

    }

    /** 停止所有网络服务和会话，关闭连接缓存并取消仍在进行的记录。 */
    fun stop() {

        synchronized(engineLifecycleLock) {

            stopNetworkServices()

        }

    }

    /**
     * 更新运行时偏好，接收策略即时生效。端口或直连策略变化由运行时协调器串行停止和启动监听器。
     *
     * @param appSettings 最新运行时配置；别名变化时刷新设备公告，避免额外创建与生命周期竞争的重启任务。
     */
    fun syncSettings(
        appSettings: AppSettings
    ) {

        val previousSettings = this.appSettings
        this.appSettings = appSettings
        transferReceiver.syncReceivingPolicy(appSettings = appSettings)
        if (previousSettings.alias != appSettings.alias) {

            peerDiscovery.refreshDiscoveredPeers()

        }

    }

    // 设备发现与手动注册入口
    /** 刷新本机地址、清理过期设备并重新公告在线状态。 */
    fun refreshDiscoveredPeers() = peerDiscovery.refreshDiscoveredPeers()

    /**
     * 注册手动输入的设备地址，并将成功返回的设备信息写入发现列表。
     *
     * @param deviceAddress 用户输入的设备 IP、主机或 HTTP 地址，交由传输层校验和注册。
     * @return 注册成功并更新设备列表时为 Ok；地址或连接失败时为 Err，不发布额外重复错误事件。
     */
    suspend fun registerPeer(
        deviceAddress: String
    ): Result<Unit, TransferError> =
        httpTransport
            .registerPeerByAddress(deviceAddress = deviceAddress)
            .map { discoveredPeer ->

                transferStateStore.rememberDiscoveredPeer(discoveredPeer = discoveredPeer)
                diagnostics.recordEvent(message = "手动连接成功")

            }
            .onErr { error ->

                diagnostics.recordFailure(
                    operation = "手动连接失败",
                    error = error,
                )

            }

    // 文件发送、接收审批与取消入口
    /**
     * 将发送批次交给发送协调器，保留领域 Result 作为调用方的唯一失败入口。
     *
     * @param targetPeer 用户选中的接收设备，仅使用 HTTP 端点。
     * @param sharedFiles 完整待发送清单，不能为空且每项大小非负；拒绝项继续保留为单文件记录。
     * @param receiverPin 接收端可选 PIN，只参与 prepare-upload 协商。
     * @param onSessionStarted 发送器登记等待记录后，在 IO 线程回调一次本地批次标识。
     * @return 全部成功或对端无需上传时为 Ok；校验、拒绝、取消和上传失败为 Err，资源由发送器最终释放。
     */
    suspend fun sendFiles(
        targetPeer: Peer,
        sharedFiles: List<SharedFile>,
        receiverPin: String?,
        onSessionStarted: (String) -> Unit,
    ): Result<Unit, TransferError> = transferSender.sendFiles(
        targetPeer = targetPeer,
        sharedFiles = sharedFiles,
        receiverPin = receiverPin,
        onSessionStarted = onSessionStarted,
    )

    /**
     * 将用户确认或拒绝交给指定接收请求，不修改无关会话。
     *
     * @param requestId 待审批接收会话 ID，避免确认操作落到其他批次。
     * @param isAccepted true 接受上传，false 拒绝批次；仅第一次决定生效并清理审批展示。
     */
    fun respondToIncomingTransfer(
        requestId: String,
        isAccepted: Boolean,
    ) = transferReceiver.respondToIncomingTransfer(
        requestId = requestId,
        isAccepted = isAccepted,
    )

    /**
     * 按记录所属批次同时尝试取消发送或接收，实际会话组件负责资源清理。
     *
     * @param transferId 本地批次 ID 或“批次 ID:文件 ID”记录标识，未匹配的方向忽略。
     */
    fun cancelTransfer(
        transferId: String
    ) {

        transferSender.cancelOutgoingTransfer(transferRecordId = transferId)
        transferReceiver.cancelIncomingTransfer(transferRecordId = transferId)

    }

    // 监听器创建与统一资源生命周期
    /**
     * 绑定实际协议路由与错误事件，创建仅监听 HTTP 的服务端适配器。
     *
     * @param serverPort 当前设置中的监听端口，将用于 Ktor HTTP 连接器。
     * @return 绑定请求路由和领域错误回调的未启动 HTTP 服务端，所有权交给引擎生命周期管理。
     */
    private fun createHttpServer(
        serverPort: Int
    ): KtorLocalSendServer = KtorLocalSendServer(
        port = serverPort,
        handleRequest = requestRouter::routeRequest,
        reportError = transferStateStore::reportTransferError,
    )

    /**
     * 发布监听器所有权，成功后启动各后台职责；半启动状态在锁内回滚。
     *
     * @param newHttpServer 本次创建且尚未启动的服务端，在生命周期锁内登记所有权，失败时回滚全部已启动职责。
     * @param listenPort 创建本次 HTTP 监听器时的端口快照，UDP 同时使用实际端口和标准发现端口。
     * @return 监听启动成功时为 Ok；监听启动失败为 Err，finally 保证不留下半启动网络资源。
     */
    private fun startNetworkServices(
        newHttpServer: KtorLocalSendServer,
        listenPort: Int,
    ): Result<Unit, TransferError> {

        var isStartupCompleted = false
        httpServer = newHttpServer
        return try {

            httpTransport.openPeerConnections()
            newHttpServer
                .start()
                .onOk {

                    transferStateStore.markServerStarted(
                        localIpAddress = networkAddressResolver.resolveLocalIpAddress(),
                        deviceFingerprint = localDeviceFingerprint,
                    )
                    diagnostics.recordEvent(message = "局域网服务已启动 · HTTP 端口 $listenPort")
                    transferReceiver.startSessionExpiration()
                    peerDiscovery.startDiscovery(
                        listenPort = listenPort,
                        isVpnBypassEnabled = appSettings.isVpnBypassEnabled,
                    )
                    isStartupCompleted = true

                }

        } finally {

            if (!isStartupCompleted) stopNetworkServices()

        }

    }

    /** 按发现、会话、监听器、HTTP 缓存的顺序关闭资源并报告后台清理失败。 */
    private fun stopNetworkServices() {

        peerDiscovery.stopDiscovery()
        transferSender.cancelAllOutgoingTransfers()
        transferReceiver.stopReceiving()
        httpServer
            ?.stop()
            ?.onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }
        if (transferState.value.isRunning) diagnostics.recordEvent(message = "局域网服务已停止")
        httpServer = null
        httpTransport
            .closePeerConnections()
            .onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }
        transferStateStore.markServerStopped()

    }

}
