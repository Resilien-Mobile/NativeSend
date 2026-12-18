package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 组合网络组件并管理整体启停；发现、协议、发送和接收逻辑分别由专属组件负责。
 *
 * @param context 供身份存储、系统网络服务和内容解析使用的应用 Context，生命周期覆盖整个网络引擎。
 * @param applicationScope 承载端口变更重启、发现会话、超时回收和远端取消等应用级任务。
 */
class NetworkEngine(
    private val context: Context,
    private val applicationScope: CoroutineScope,
) {

    // 本机配置与生命周期
    @Volatile private var appSettings = AppSettings()
    private val engineLifecycleLock = Any()
    private val localIdentity by lazy {

        LocalIdentity(context = context)

    }
    private var httpsServer: KtorLocalSendServer? = null

    // 协议与共享传输数据
    private val transferStateStore = LocalSendTransferStateStore()
    private val protocolCodec = LocalSendProtocolCodec(
        loadAppSettings = {

            appSettings

        },
        loadLocalIdentity = {

            localIdentity

        },
    )
    private val httpTransport = LocalSendHttpTransport(
        protocolCodec = protocolCodec,
        loadLocalIdentity = {

            localIdentity

        },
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
        loadLocalCertificateFingerprint = {

            localIdentity.fingerprint

        },
    )
    private val transferSender = LocalSendTransferSender(
        context = context,
        applicationScope = applicationScope,
        protocolCodec = protocolCodec,
        httpTransport = httpTransport,
        transferStateStore = transferStateStore,
        loadLocalCertificateFingerprint = {

            localIdentity.fingerprint

        },
    )
    private val peerDiscovery = LocalSendPeerDiscovery(
        context = context,
        applicationScope = applicationScope,
        protocolCodec = protocolCodec,
        httpTransport = httpTransport,
        transferStateStore = transferStateStore,
        loadLocalCertificateFingerprint = {

            localIdentity.fingerprint

        },
        networkAddressResolver = networkAddressResolver,
    )
    private val requestRouter = LocalSendRequestRouter(
        protocolCodec = protocolCodec,
        transferReceiver = transferReceiver,
        transferStateStore = transferStateStore,
        loadLocalCertificateFingerprint = {

            localIdentity.fingerprint

        },
    )

    // 对外只读数据和独立事件
    val transferState = transferStateStore.transferState
    val receivedFileEvents = transferStateStore.receivedFileEvents
    val transferErrors = transferStateStore.transferErrors

    // 网络引擎启动与配置同步
    /**
     * 在 IO 调度器启动 HTTPS 与发现服务；失败时只清理由本次启动创建的监听器。
     *
     * @param appSettings 本次启用的监听端口与收发策略，先保存为当前配置；已有监听器时不重复创建。
     * @return HTTPS 监听成功并安排接收回收与设备发现时为 Ok，发现失败单独上报；监听启动失败时为 Err，并回滚本次资源。
     */
    suspend fun start(
        appSettings: AppSettings
    ): Result<Unit, TransferError> {

        var createdHttpsServer: KtorLocalSendServer? = null
        return catchingResult(
            mapError = { error ->

                TransferError(
                    message = "无法启动局域网服务：${error.message ?: "请重新打开应用"}",
                    cause = error,
                )

            },
        ) {

            withContext(context = Dispatchers.IO) {

                synchronized(engineLifecycleLock) {

                    this@NetworkEngine.appSettings = appSettings
                    if (httpsServer != null) return@synchronized Ok(value = Unit)
                    val newHttpsServer = createHttpsServer(serverPort = appSettings.port)
                    createdHttpsServer = newHttpsServer
                    startNetworkServices(newHttpsServer = newHttpsServer)

                }

            }

        }
            .flatten()
            .onErr {

                synchronized(engineLifecycleLock) {

                    if (createdHttpsServer != null && httpsServer === createdHttpsServer) stopNetworkServices()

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
     * 更新运行时偏好，接收政策即时生效；端口改变时重启监听器。
     *
     * @param appSettings 最新运行时配置；接收策略立即同步，端口改变时在应用作用域重启，别名改变时刷新设备公告。
     */
    fun syncSettings(
        appSettings: AppSettings
    ) {

        val previousSettings = this.appSettings
        this.appSettings = appSettings
        transferReceiver.syncReceivingPolicy(appSettings = appSettings)
        val shouldRestartServer = synchronized(engineLifecycleLock) {

            previousSettings.port != appSettings.port && httpsServer != null

        }
        if (shouldRestartServer) {

            applicationScope.launch(context = Dispatchers.IO) {

                stop()
                start(appSettings = appSettings)
                    .onErr { transferError ->

                        transferStateStore.reportTransferError(transferError = transferError)

                    }

            }

        } else if (previousSettings.alias != appSettings.alias) {

            peerDiscovery.refreshDiscoveredPeers()

        }

    }

    // 设备发现与手动注册入口
    /** 刷新本机地址、清理过期设备并重新公告在线状态。 */
    fun refreshDiscoveredPeers() = peerDiscovery.refreshDiscoveredPeers()

    /**
     * 注册手动输入的设备地址，并将成功返回的设备信息写入发现列表。
     *
     * @param deviceAddress 用户输入的设备 IP、主机或 http/https 地址，交由传输层校验和注册。
     * @return 注册成功并更新设备列表时为 Ok；地址或连接失败时为 Err，不发布额外重复错误事件。
     */
    suspend fun registerPeer(
        deviceAddress: String
    ): Result<Unit, TransferError> =
        httpTransport
            .registerPeerByAddress(deviceAddress = deviceAddress)
            .onOk { discoveredPeer ->

                transferStateStore.rememberDiscoveredPeer(
                    discoveredPeer = discoveredPeer,
                    localCertificateFingerprint = localIdentity.fingerprint,
                )

            }
            .map {

                Unit

            }

    // 文件发送、接收审批与取消入口
    /**
     * 将发送批次交给发送协调器，保留领域 Result 作为调用方的唯一失败入口。
     *
     * @param targetPeer 用户选中的接收设备，缺少 HTTPS 指纹时发送器会先确认设备身份。
     * @param sharedFiles 完整待发送清单，不能为空且每项大小非负；拒绝项继续保留为单文件记录。
     * @param receiverPin 接收端可选 PIN，只参与 prepare-upload 协商。
     * @return 全部成功或对端无需上传时为 Ok；校验、拒绝、取消和上传失败为 Err，资源由发送器最终释放。
     */
    suspend fun sendFiles(
        targetPeer: Peer,
        sharedFiles: List<SharedFile>,
        receiverPin: String?,
    ): Result<Unit, TransferError> = transferSender.sendFiles(
        targetPeer = targetPeer,
        sharedFiles = sharedFiles,
        receiverPin = receiverPin,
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
     * @param transferId 本地“批次 ID:文件 ID”记录标识，分别尝试定位发送和接收批次并取消整批，未匹配方向忽略。
     */
    fun cancelTransfer(
        transferId: String
    ) {

        transferSender.cancelOutgoingTransfer(transferRecordId = transferId)
        transferReceiver.cancelIncomingTransfer(transferRecordId = transferId)

    }

    // 监听器创建与统一资源生命周期
    /**
     * 绑定实际协议路由与错误事件，创建仅监听 HTTPS 的服务端适配器。
     *
     * @param serverPort 当前设置中的监听端口，将用于 Ktor SSL 连接器。
     * @return 绑定本机身份、请求路由和领域错误回调的未启动 HTTPS 服务端，所有权交给引擎生命周期管理。
     */
    private fun createHttpsServer(
        serverPort: Int
    ): KtorLocalSendServer = KtorLocalSendServer(
        port = serverPort,
        identity = localIdentity,
        handleRequest = requestRouter::routeRequest,
        reportError = transferStateStore::reportTransferError,
    )

    /**
     * 发布监听器所有权，成功后启动各后台职责；半启动状态在锁内回滚。
     *
     * @param newHttpsServer 本次创建且尚未启动的服务端，在生命周期锁内登记所有权，失败时回滚全部已启动职责。
     * @return 监听启动成功时为 Ok；监听启动失败为 Err，finally 保证不留下半启动网络资源。
     */
    private fun startNetworkServices(
        newHttpsServer: KtorLocalSendServer
    ): Result<Unit, TransferError> {

        var isStartupCompleted = false
        httpsServer = newHttpsServer
        return try {

            httpTransport.openPeerConnections()
            newHttpsServer
                .start()
                .onOk {

                    transferStateStore.markServerStarted(
                        localIpAddress = networkAddressResolver.resolveLocalIpAddress(),
                        certificateFingerprint = localIdentity.fingerprint,
                    )
                    transferReceiver.startSessionExpiration()
                    peerDiscovery.startDiscovery()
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
        httpsServer
            ?.stop()
            ?.onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }
        httpsServer = null
        httpTransport
            .closePeerConnections()
            .onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }
        transferStateStore.markServerStopped()

    }

}
