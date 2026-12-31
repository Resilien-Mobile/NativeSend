package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.wifi.WifiManager
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.DEFAULT_LISTEN_PORT
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.andThen
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.getOrElse
import com.github.michaelbull.result.map
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import java.io.IOException
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 负责 UDP 设备公告、HTTP 补充发现、设备保鲜和网络切换重建，不参与文件会话审批或收发。
 *
 * @param diagnostics 记录组播监听、发现路径以及注册回执，忽略未响应的候选地址。
 * @param context 取得应用 Context、连接管理器和 Wi-Fi 组播锁，不保留界面 Context。
 * @param applicationScope 作为每轮独立发现 SupervisorJob 的父作用域，引擎停止时会撤销该轮全部任务。
 * @param protocolCodec 编解码本机公告和对端设备身份，不处理文件正文。
 * @param httpTransport 接到请求回应的公告后注册设备，更新对端返回的设备信息。
 * @param transferStateStore 更新设备列表、本机地址及独立发现错误事件。
 * @param networkAdapter 观察可用链路并按当前网络决定是否需要 HTTP 补充发现。
 * @param networkAddressResolver 查询当前 IPv4 地址及可参与组播的网卡，网络切换后重新计算。
 */
internal class LocalSendPeerDiscovery(
    private val diagnostics: LocalSendDiagnostics,
    context: Context,
    private val applicationScope: CoroutineScope,
    private val protocolCodec: LocalSendProtocolCodec,
    private val httpTransport: LocalSendHttpTransport,
    private val transferStateStore: LocalSendTransferStateStore,
    private val networkAddressResolver: LocalNetworkAddressResolver,
    private val networkAdapter: LocalSendNetworkAdapter,
) {

    // 发现会话与网络变更
    private val applicationContext = context.applicationContext
    private val discoveryLifecycleLock = Any()
    private var isDiscoveryEnabled = false
    private var activeDiscoveryGeneration = 0L
    private var activeDiscoveryPorts = setOf(DEFAULT_LISTEN_PORT)
    private var discoverySessionJob: CompletableJob? = null
    private var discoveryCoroutineScope: CoroutineScope? = null

    // 组播资源与周期任务
    private val multicastReceivers = mutableMapOf<MulticastSocket, Job>()
    private var wifiMulticastLock: WifiManager.MulticastLock? = null
    private var periodicAnnouncementJob: Job? = null
    private var httpDiscoveryJob: Job? = null
    private var activeDiscoveryNetwork: LocalSendDiscoveryNetwork? = null

    // 发现启动、停止与主动刷新
    /**
     * 启动独立发现会话、网络监听和周期公告，组播不可用时仍保留手动 HTTP 注册能力。
     *
     * @param isVpnBypassEnabled 是否允许根据系统 VPN 或 Fake-IP 检测结果选择直连。
     * @param listenPort 本轮 HTTP 实际端口。自定义端口和协议默认端口都参与 UDP 发现，公告只声明实际 HTTP 端口。
     */
    fun startDiscovery(
        listenPort: Int,
        isVpnBypassEnabled: Boolean,
    ) {

        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法启动附近设备发现，可尝试手动连接设备",
                    cause = error,
                )

            },
        ) {

            synchronized(discoveryLifecycleLock) {

                if (isDiscoveryEnabled) return@synchronized
                isDiscoveryEnabled = true
                activeDiscoveryGeneration += 1
                // 同机其他接收端可能占用默认 TCP 端口，仍需与默认设置的 LocalSend 互相发现。
                activeDiscoveryPorts = setOf(listenPort, DEFAULT_LISTEN_PORT)
                val discoveryJob = SupervisorJob(parent = applicationScope.coroutineContext[Job])
                val discoveryScope = CoroutineScope(context = applicationScope.coroutineContext + discoveryJob)
                discoverySessionJob = discoveryJob
                discoveryCoroutineScope = discoveryScope
                periodicAnnouncementJob = launchPeriodicAnnouncements(discoveryScope = discoveryScope)
                observeDiscoveryRoutes(
                    discoveryScope = discoveryScope,
                    expectedDiscoverySession = discoveryJob,
                    isVpnBypassEnabled = isVpnBypassEnabled,
                )

            }

        }
            .onErr { transferError ->

                stopDiscovery()
                transferStateStore.reportTransferError(transferError = transferError)

            }

    }

    /** 取消发现和注册任务、撤销网络回调，并释放组播套接字与 Wi-Fi 组播锁。 */
    fun stopDiscovery() {

        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法停止附近设备发现",
                    cause = error,
                )

            },
        ) {

            synchronized(discoveryLifecycleLock) {

                isDiscoveryEnabled = false
                activeDiscoveryGeneration += 1
                periodicAnnouncementJob?.cancel()
                periodicAnnouncementJob = null
                httpDiscoveryJob?.cancel()
                httpDiscoveryJob = null
                activeDiscoveryNetwork = null
                discoverySessionJob?.cancel()
                discoverySessionJob = null
                discoveryCoroutineScope = null
                releaseMulticastResources()

            }

        }
            .onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }

    }

    /** 更新当前地址、移除过期设备并主动发出一次公告，任务随本次发现会话停止。 */
    fun refreshDiscoveredPeers() {

        val activeDiscoveryScope = synchronized(discoveryLifecycleLock) {

            discoveryCoroutineScope.takeIf {

                isDiscoveryEnabled

            }

        } ?: return
        activeDiscoveryScope.launch(context = Dispatchers.IO) {

            diagnostics.recordEvent(
                message = "手动刷新附近设备",
                level = DiagnosticLogLevel.Debug,
            )
            refreshPeerAddressesAndAnnounce(shouldFindNewPeers = true)

        }

    }

    // 路由观察与发现重建
    /**
     * 在发现会话内串行应用适配器选择，合并系统连续的链路通知。会话结束时同步取消观察。
     *
     * @param discoveryScope 当前监听周期的发现协程作用域。
     * @param expectedDiscoverySession 旧会话的迟到结果不得改动新一轮监听器。
     * @param isVpnBypassEnabled 是否允许自动选择局域网直连适配器。
     */
    @OptIn(FlowPreview::class)
    private fun observeDiscoveryRoutes(
        discoveryScope: CoroutineScope,
        expectedDiscoverySession: Job,
        isVpnBypassEnabled: Boolean,
    ) {

        discoveryScope.launch(context = Dispatchers.IO) {

            catchingResult(
                mapError = { cause ->

                    createDiscoveryError(
                        message = "无法监听网络变化，已使用系统网络",
                        cause = cause,
                    )

                },
            ) {

                networkAdapter
                    .observeRoutes(isVpnBypassEnabled = isVpnBypassEnabled)
                    .debounce(timeoutMillis = 400)
                    .distinctUntilChanged()
                    .collect { discoveryNetwork ->

                        rebuildDiscoveryForCurrentNetwork(
                            expectedDiscoverySession = expectedDiscoverySession,
                            discoveryNetwork = discoveryNetwork,
                        )

                    }

            }
                .onErr { transferError ->

                    rebuildDiscoveryForCurrentNetwork(
                        expectedDiscoverySession = expectedDiscoverySession,
                        discoveryNetwork = null,
                    )
                    if (expectedDiscoverySession.isActive) {

                        transferStateStore.reportTransferError(transferError = transferError)

                    }

                }

        }

    }

    /**
     * 地址查询完成后确认发现会话仍属于预期代次，再清除旧设备并重建组播接口。
     *
     * @param discoveryNetwork 本次发现可使用的 Wi-Fi 网段与请求路径。网络监听失败时仅保留系统组播。
     * @param expectedDiscoverySession 安排重建时的会话标识；地址查询后再次校验，防止已停止任务清空新设备或重建新一轮资源。
     */
    private fun rebuildDiscoveryForCurrentNetwork(
        expectedDiscoverySession: Job,
        discoveryNetwork: LocalSendDiscoveryNetwork?,
    ) {

        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "网络变化后无法恢复设备发现",
                    cause = error,
                )

            },
        ) {

            val currentIpAddress = networkAddressResolver.resolveLocalIpAddress(
                wifiRoute = discoveryNetwork?.boundWifiRoute,
            )
            synchronized(discoveryLifecycleLock) {

                if (discoverySessionJob !== expectedDiscoverySession || !expectedDiscoverySession.isActive) return@synchronized null
                val activeDiscoveryScope = discoveryCoroutineScope ?: return@synchronized null
                activeDiscoveryGeneration += 1
                httpDiscoveryJob?.cancel()
                httpDiscoveryJob = null
                releaseMulticastResources()
                val previousNetwork = activeDiscoveryNetwork
                activeDiscoveryNetwork = httpTransport.updateDiscoveryNetwork(network = discoveryNetwork)

                // HTTP 监听器先启动，首次网络回调不能抹去已经收到的注册。仅在实际换网时清表。
                val hasNetworkChanged = previousNetwork?.localNetwork != discoveryNetwork?.localNetwork ||
                    transferStateStore.transferState.value.localIp != currentIpAddress
                if (previousNetwork != null && hasNetworkChanged) {

                    transferStateStore.clearDiscoveredPeers(localIpAddress = currentIpAddress)

                } else {

                    transferStateStore.refreshDiscoveredPeers(localIpAddress = currentIpAddress)

                }
                startMulticastReception(discoveryScope = activeDiscoveryScope)
                diagnostics.recordDiscoveryNetwork(
                    network = discoveryNetwork,
                    multicastListenerCount = multicastReceivers.size,
                )
                activeDiscoveryGeneration

            }

        }
            .onOk { rebuiltDiscoveryGeneration ->

                if (rebuiltDiscoveryGeneration != null) {

                    announceLocalDevice(
                        expectedDiscoveryGeneration = rebuiltDiscoveryGeneration,
                        shouldRequestPeerResponses = true,
                    )
                    scheduleHttpDiscovery(
                        expectedDiscoveryGeneration = rebuiltDiscoveryGeneration,
                        shouldFindNewPeers = true,
                    )

                }

            }
            .onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }

    }

    // 组播监听创建与网卡加入
    /**
     * 创建可复用的组播监听器，只要至少一个网卡加入成功就开始接收。
     *
     * @param discoveryScope 当前发现会话的作用域，用于启动阻塞接收任务；组播套接字和 Wi-Fi 锁在本组件登记并由停止或失败路径释放。
     */
    private fun startMulticastReception(
        discoveryScope: CoroutineScope
    ) {

        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法启动附近设备发现，可尝试手动连接设备",
                    cause = error,
                )

            },
        ) {

            val wifiManager = applicationContext.getSystemService(WifiManager::class.java)
            val multicastLock = wifiManager?.createMulticastLock("NativeSend-discovery")
            wifiMulticastLock = multicastLock
            multicastLock?.setReferenceCounted(false)
            multicastLock?.acquire()
            // 各端口独立加入组播。默认端口被其他应用独占时，自定义端口仍能收发。
            var firstFailure: TransferError? = null
            val receiverGeneration = activeDiscoveryGeneration
            activeDiscoveryPorts.forEach { discoveryPort ->

                openDiscoverySocket(discoveryPort = discoveryPort)
                    .onOk { multicastSocket ->

                        multicastReceivers[multicastSocket] = discoveryScope.launch(context = Dispatchers.IO) {

                            receivePeerAnnouncements(
                                multicastSocket = multicastSocket,
                                expectedDiscoveryGeneration = receiverGeneration,
                            )

                        }

                    }
                    .onErr { failure ->

                        if (firstFailure == null) firstFailure = failure

                    }

            }
            val failure = firstFailure
            if (multicastReceivers.isEmpty() && failure != null) Err(error = failure) else Ok(value = Unit)

        }
            .flatten()
            .onErr { transferError ->

                releaseMulticastResources(originalFailure = transferError.cause)
                transferStateStore.reportTransferError(transferError = transferError)

            }

    }

    /**
     * 优先将组播绑定到指定 Wi-Fi。系统拒绝显式绑定时，改用普通套接字在同一网卡上收发公告。
     * 发现回退只包含设备信息，不会让文件、PIN 或上传令牌跨网络重试。
     *
     * @param wifiRoute 当前发现代次选中的 Wi-Fi 链路，关闭直连时为 null。
     * @return 尚未占用 UDP 端口的组播套接字，调用方负责关闭。
     */
    private fun createDiscoveryMulticastSocket(
        wifiRoute: LocalSendWifiRoute?,
    ): MulticastSocket {

        val multicastSocket = MulticastSocket(null)
        if (wifiRoute == null || wifiRoute.isBlocked) return multicastSocket
        return catchingResult(mapError = { it }) {

            wifiRoute.network.bindSocket(multicastSocket)
            multicastSocket

        }
            .getOrElse { bindingFailure ->

                multicastSocket.close()
                if (bindingFailure !is IOException && bindingFailure !is SecurityException) throw bindingFailure
                MulticastSocket(null)

            }

    }

    /**
     * 在一个 UDP 端口加入各可用网卡的发现组，绑定失败时立即释放本次套接字。
     *
     * @param discoveryPort 接收公告的端口，独立于文件上传使用的 HTTP 端口。
     * @return 已加入至少一个网卡的套接字，或该端口的绑定及组播错误。
     */
    private fun openDiscoverySocket(
        discoveryPort: Int,
    ): Result<MulticastSocket, TransferError> = catchingResult(
        mapError = { cause ->

            createDiscoveryError(
                message = "无法监听设备发现端口 $discoveryPort",
                cause = cause,
            )

        },
    ) {

        val wifiRoute = httpTransport.wifiRoute
        val multicastSocket = createDiscoveryMulticastSocket(wifiRoute = wifiRoute)
        var hasJoinedGroup = false
        try {

            multicastSocket.reuseAddress = true
            multicastSocket.bind(InetSocketAddress(discoveryPort))
            val groupAddress = InetSocketAddress(LOCAL_SEND_MULTICAST_ADDRESS, discoveryPort)
            tryMulticastOnAvailableInterfaces(
                wifiRoute = wifiRoute,
                failureMessage = "没有可用于组播发现的网络接口，可尝试手动连接设备",
            ) { networkInterface ->

                multicastSocket.joinGroup(groupAddress, networkInterface)

            }
                .map {

                    hasJoinedGroup = true
                    multicastSocket

                }

        } finally {

            if (!hasJoinedGroup) multicastSocket.close()

        }

    }
        .flatten()

    /**
     * 加入组播和发送公告均尝试所有可用网卡，允许部分网卡不可用。
     *
     * @param wifiRoute 与本次套接字绑定一致的路由快照。
     * @param failureMessage 无可用网卡或全部失败时的用户提示。
     * @param multicastOperation 对每张网卡执行一次的组播操作。
     * @return 至少一张网卡成功时为 Ok，否则返回保留首个异常及附加原因的发现错误。
     */
    private fun tryMulticastOnAvailableInterfaces(
        wifiRoute: LocalSendWifiRoute?,
        failureMessage: String,
        multicastOperation: (NetworkInterface) -> Unit,
    ): Result<Unit, TransferError> {

        var hasSucceeded = false
        var firstFailure: Throwable? = null
        networkAddressResolver
            .listMulticastNetworkInterfaces(wifiRoute = wifiRoute)
            .forEach { networkInterface ->

                catchingResult(mapError = { it }) {

                    multicastOperation(networkInterface)

                }
                    .onOk {

                        hasSucceeded = true

                    }
                    .onErr { interfaceFailure ->

                        val originalFailure = firstFailure
                        if (originalFailure == null) {

                            firstFailure = interfaceFailure

                        } else if (originalFailure !== interfaceFailure) {

                            originalFailure.addSuppressed(interfaceFailure)

                        }

                    }

            }
        if (hasSucceeded) return Ok(value = Unit)
        return Err(
            error = createDiscoveryError(
                message = failureMessage,
                cause = firstFailure,
            ),
        )

    }

    // 公告接收与对端注册
    /**
     * 读取组播报文，连续失败只发布一次错误；关闭套接字时结束阻塞接收。
     *
     * @param multicastSocket 本轮独占的阻塞组播监听套接字，关闭它可唤醒并结束接收循环。
     * @param expectedDiscoveryGeneration 监听器建立时的网络代次，旧代次的公告和错误不得写入新状态。
     */
    private suspend fun receivePeerAnnouncements(
        multicastSocket: MulticastSocket,
        expectedDiscoveryGeneration: Long,
    ) {

        val datagramBuffer = ByteArray(size = 65_507)
        var hasReportedConsecutiveFailure = false
        while (currentCoroutineContext()
                .isActive && !multicastSocket.isClosed) {

            val announcementResult = catchingResult(
                mapError = { error ->

                    createDiscoveryError(
                        message = "无法接收设备发现消息",
                        cause = error,
                    )

                },
            ) {

                val discoveryDatagram = DatagramPacket(
                    datagramBuffer,
                    datagramBuffer.size,
                )
                multicastSocket.receive(discoveryDatagram)
                acceptPeerAnnouncement(
                    discoveryDatagram = discoveryDatagram,
                    expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                )

            }
            announcementResult
                .onOk {

                    hasReportedConsecutiveFailure = false

                }
                .onErr { transferError ->

                    if (!multicastSocket.isClosed && !hasReportedConsecutiveFailure) {

                        reportDiscoveryErrorIfCurrent(
                            expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                            transferError = transferError,
                        )
                        hasReportedConsecutiveFailure = true

                    }

                }
            if (announcementResult.isErr && !multicastSocket.isClosed) delay(timeMillis = 200)

        }

    }

    /**
     * 解析设备公告并忽略本机，再为需要回复的对端启动本会话内的 HTTP 注册。
     *
     * @param discoveryDatagram 已收到的单个 UTF-8 JSON 报文，实际发送 IP 取自数据包地址。
     * @param expectedDiscoveryGeneration 该报文所属监听代次；匹配当前运行代次才更新设备，并按 announce 标记触发回应注册。
     */
    private fun acceptPeerAnnouncement(
        discoveryDatagram: DatagramPacket,
        expectedDiscoveryGeneration: Long,
    ) {

        val remoteDeviceInfo = JSONObject(
            String(
                bytes = discoveryDatagram.data,
                offset = discoveryDatagram.offset,
                length = discoveryDatagram.length,
                charset = Charsets.UTF_8,
            ),
        )
        // 不向仅提供其他协议的端点发起连接，也不将正常的不兼容公告报告为运行错误。
        if (!protocolCodec.supportsHttp(deviceInfo = remoteDeviceInfo)) return
        val remoteFingerprint = remoteDeviceInfo.optString("fingerprint")
        if (remoteFingerprint.isBlank() || remoteFingerprint == transferStateStore.transferState.value.fingerprint) {

            return

        }
        val remoteIpAddress = discoveryDatagram.address.hostAddress ?: return
        val discoveredPeer = protocolCodec.decodePeerInfo(
            deviceInfo = remoteDeviceInfo,
            remoteIpAddress = remoteIpAddress,
        )
        synchronized(discoveryLifecycleLock) {

            if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return
            transferStateStore.rememberDiscoveredPeer(
                discoveredPeer = discoveredPeer,
            )
            if (remoteDeviceInfo.optBoolean(
                    "announce",
                    false,
                )
            ) {

                registerAnnouncingPeer(
                    discoveredPeer = discoveredPeer,
                    expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                )

            }

        }

    }

    /**
     * 用 HTTP 交换设备信息；注册失败时通过 announce=false 的组播消息回退回复。
     *
     * @param discoveredPeer 从公告解码的设备，以其地址发起 HTTP 注册，成功后用注册结果更新公告信息。
     * @param expectedDiscoveryGeneration 发起注册时的网络代次；注册完成后只允许当前代次更新列表或上报错误。
     */
    private fun registerAnnouncingPeer(
        discoveredPeer: Peer,
        expectedDiscoveryGeneration: Long,
    ) {

        val activeDiscoveryScope = discoveryCoroutineScope ?: return
        val discoveryNetwork = activeDiscoveryNetwork
        activeDiscoveryScope.launch(context = Dispatchers.IO) {

            val registrationResult = httpTransport
                .resolveHttpRoute(targetPeer = discoveredPeer)
                .andThen { route ->

                    if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return@launch
                    if (discoveryNetwork?.wifiRoute != null &&
                        !networkAdapter.isCurrentNetwork(discoveryNetwork = discoveryNetwork)
                    ) return@launch
                    httpTransport.registerPeerWithDeviceInfo(
                        targetPeer = discoveredPeer,
                        registrationRoute = route,
                    )

                }
            synchronized(discoveryLifecycleLock) {

                if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return@synchronized
                registrationResult.onOk { registeredPeer ->

                    diagnostics.recordEvent(
                        message = "已回应 UDP 公告，设备注册成功",
                        level = DiagnosticLogLevel.Debug,
                    )

                    transferStateStore.rememberDiscoveredPeer(
                        discoveredPeer = registeredPeer,
                    )

                }

            }
            // 对方可能暂时无法接收 TCP。保留已发现的设备并以组播回应，避免每轮公告都打断用户。
            registrationResult.onErr { error ->

                if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return@onErr
                diagnostics.recordFailure(
                    operation = "设备注册失败，改用 UDP 组播回应",
                    error = error,
                    level = DiagnosticLogLevel.Warning,
                )
                announceLocalDevice(
                    expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                    shouldRequestPeerResponses = false,
                )

            }

        }

    }

    // 周期刷新与本机公告
    /**
     * 每 30 秒刷新本机地址和设备有效期，再发布一次请求回复的公告。
     *
     * @param discoveryScope 当前发现会话的作用域，周期刷新任务随该会话取消。
     * @return 每个发现间隔刷新地址、移除过期设备并发布请求回应公告的 Job，由停止入口取消。
     */
    private fun launchPeriodicAnnouncements(
        discoveryScope: CoroutineScope
    ): Job =
        discoveryScope.launch(context = Dispatchers.IO) {

            var consecutiveEmptyRounds = 0
            while (isActive) {

                delay(timeMillis = LOCAL_SEND_DISCOVERY_INTERVAL_MILLIS)
                consecutiveEmptyRounds = if (transferStateStore.transferState.value.peers.isEmpty()) {

                    consecutiveEmptyRounds + 1

                } else {

                    0

                }
                refreshPeerAddressesAndAnnounce(
                    shouldFindNewPeers = shouldRetryEmptyDiscovery(consecutiveEmptyRounds = consecutiveEmptyRounds),
                )

            }

        }

    /** 在锁外查询平台地址，再按发现代次原子更新列表，防止停止后写回旧网络信息。 */
    private fun refreshPeerAddressesAndAnnounce(
        shouldFindNewPeers: Boolean,
    ) {

        val discoveryGeneration = synchronized(discoveryLifecycleLock) {

            activeDiscoveryGeneration.takeIf {

                isDiscoveryEnabled

            }

        } ?: return
        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法刷新附近设备",
                    cause = error,
                )

            },
        ) {

            val localIpAddress = networkAddressResolver.resolveLocalIpAddress(wifiRoute = httpTransport.wifiRoute)
            synchronized(discoveryLifecycleLock) {

                if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = discoveryGeneration)) return@synchronized
                transferStateStore.refreshDiscoveredPeers(localIpAddress = localIpAddress)

            }
            announceLocalDevice(
                expectedDiscoveryGeneration = discoveryGeneration,
                shouldRequestPeerResponses = true,
            )
            scheduleHttpDiscovery(
                expectedDiscoveryGeneration = discoveryGeneration,
                shouldFindNewPeers = shouldFindNewPeers,
            )

        }
            .onErr { transferError ->

                reportDiscoveryErrorIfCurrent(
                    expectedDiscoveryGeneration = discoveryGeneration,
                    transferError = transferError,
                )

            }

    }

    /**
     * 给组播留出回应时间，再由适配器选择可用的补充发现方式。
     * 同一网络只运行一轮，网络切换时取消旧任务，并在写入设备列表前复核代次。
     *
     * @param expectedDiscoveryGeneration 本次公告对应的网络代次。
     * @param shouldFindNewPeers 启动、用户刷新或空列表限频重试时为 true，其他周期仅保鲜已有设备。
     */
    private fun scheduleHttpDiscovery(
        expectedDiscoveryGeneration: Long,
        shouldFindNewPeers: Boolean,
    ) {

        synchronized(discoveryLifecycleLock) {

            if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return
            if (httpDiscoveryJob?.isActive == true) return
            val discoveryNetwork = activeDiscoveryNetwork ?: return
            val discoveryScope = discoveryCoroutineScope ?: return
            httpDiscoveryJob = discoveryScope.launch(context = Dispatchers.IO) {

                if (shouldFindNewPeers) delay(timeMillis = 800)
                val knownPeers = transferStateStore.transferState.value.peers
                if (!shouldFindNewPeers && knownPeers.isEmpty()) return@launch

                // 单个地址无响应由查询层忽略。平台网络查询异常仅报告一次，并保留原有的组播监听。
                catchingResult(
                    mapError = { cause ->

                        createDiscoveryError(
                            message = "无法通过局域网发现设备",
                            cause = cause,
                        )

                    },
                ) {

                    var verifiedPeerCount = 0
                    networkAdapter
                        .discoverHttpPeers(
                            discoveryNetwork = discoveryNetwork,
                            knownPeers = knownPeers,
                            localFingerprint = transferStateStore.transferState.value.fingerprint,
                            shouldFindNewPeers = shouldFindNewPeers,
                            fetchPeerInfo = httpTransport::findLocalSendPeer,
                            registerPeer = ::registerHttpPeer,
                        )
                        .collect { peer ->

                            verifiedPeerCount++
                            rememberHttpPeer(
                                expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                                peer = peer,
                            )

                        }
                    if (shouldFindNewPeers && isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) {

                        diagnostics.recordDiscoveryResult(
                            verifiedPeerCount = verifiedPeerCount,
                            nearbyPeerCount = transferStateStore.transferState.value.peers.size,
                        )

                    }

                }
                    .onErr { transferError ->

                        reportDiscoveryErrorIfCurrent(
                            expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                            transferError = transferError,
                        )

                    }

            }

        }

    }

    /** 向已核验端点回送本机信息，失败仅记录警告，不中断其他地址的发现。 */
    private suspend fun registerHttpPeer(
        peer: Peer,
        route: LocalSendHttpRoute,
    ): Result<Peer, TransferError> = httpTransport
        .registerPeerWithDeviceInfo(
            targetPeer = peer,
            registrationRoute = route,
        )
        .onOk {

            diagnostics.recordEvent(
                message = "HTTP 发现 · 对端已确认设备注册",
                level = DiagnosticLogLevel.Debug,
            )

        }
        .onErr { error ->

            diagnostics.recordFailure(
                operation = "HTTP 发现 · 对端未确认设备注册",
                error = error,
                level = DiagnosticLogLevel.Warning,
            )

        }

    /** 在同一临界区核验代次并发布设备，避免旧网络最后一个响应污染新列表。 */
    private fun rememberHttpPeer(
        expectedDiscoveryGeneration: Long,
        peer: Peer,
    ) {

        synchronized(discoveryLifecycleLock) {

            if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return
            transferStateStore.rememberDiscoveredPeer(discoveredPeer = peer)

        }

    }

    /**
     * 使用独立临时套接字发布本机信息，避免与阻塞接收共享 DatagramSocket 监视器。
     *
     * @param expectedDiscoveryGeneration 公告所属网络代次，发送前及每个网卡发送前均确认仍有效。
     * @param shouldRequestPeerResponses true 将 announce 设为 true 请求其他设备注册回应；false 仅回应自身信息以避免相互循环。
     */
    private fun announceLocalDevice(
        expectedDiscoveryGeneration: Long,
        shouldRequestPeerResponses: Boolean,
    ) {

        // 在同一临界区确认代次和读取端口，防止旧公告发往重启后的新端口。
        val (announcementPorts, wifiRoute) = synchronized(discoveryLifecycleLock) {

            if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return
            activeDiscoveryPorts to httpTransport.wifiRoute

        }
        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法发送设备发现消息",
                    cause = error,
                )

            },
        ) {

            val announcementBytes = protocolCodec
                .createLocalDeviceInfo()
                .put(
                    "announce",
                    shouldRequestPeerResponses,
                )
                .toString()
                .toByteArray(charset = Charsets.UTF_8)
            createDiscoveryMulticastSocket(wifiRoute = wifiRoute)
                .use { announcementSocket ->

                    announcementSocket.bind(InetSocketAddress(0))
                    announcementSocket.timeToLive = 1
                    val multicastAddress = InetAddress.getByName(LOCAL_SEND_MULTICAST_ADDRESS)
                    val announcementPacket = DatagramPacket(
                        announcementBytes,
                        announcementBytes.size,
                        multicastAddress,
                        announcementPorts.first(),
                    )
                    tryMulticastOnAvailableInterfaces(
                        wifiRoute = wifiRoute,
                        failureMessage = "没有可用于发送设备发现消息的网络接口",
                    ) { multicastNetworkInterface ->

                        if (isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) {

                            announcementSocket.networkInterface = multicastNetworkInterface
                            announcementPorts.forEach { destinationPort ->

                                announcementPacket.port = destinationPort
                                announcementSocket.send(announcementPacket)

                            }

                        }

                    }

                }

        }
            .flatten()
            .onErr { transferError ->

                reportDiscoveryErrorIfCurrent(
                    expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                    transferError = transferError,
                )

            }

    }

    // 组播资源释放与错误保留
    /**
     * 清空当前组播资源后逐项释放，清理失败附加原始原因或单独上报领域错误。
     *
     * @param originalFailure 触发释放的原始原因；非 null 时将关闭失败附加为 suppressed，null 时独立发布清理领域错误。
     */
    private fun releaseMulticastResources(
        originalFailure: Throwable? = null
    ) {

        // 网络重建和停止都持有生命周期锁，逐个关闭以唤醒阻塞中的 receive。
        multicastReceivers.forEach { (socket, receiverJob) ->

            receiverJob.cancel()
            socket.close()

        }
        multicastReceivers.clear()
        val releasingMulticastLock = wifiMulticastLock
        wifiMulticastLock = null
        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法释放设备发现资源",
                    cause = error,
                )

            },
        ) {

            releasingMulticastLock?.let { multicastLock ->

                if (multicastLock.isHeld) multicastLock.release()

            }

        }
            .onErr { cleanupError ->

                preserveDiscoveryCleanupError(
                    originalFailure = originalFailure,
                    cleanupError = cleanupError,
                )

            }

    }

    /**
     * 在已有失败上保留清理原因；独立停止操作的清理失败直接进入错误事件队列。
     *
     * @param originalFailure 已发生的启动或发现异常，存在时接收清理异常作为附加原因，不改变最初失败。
     * @param cleanupError 套接字关闭或 Wi-Fi 锁释放失败；无原始失败时作为独立事件上报。
     */
    private fun preserveDiscoveryCleanupError(
        originalFailure: Throwable?,
        cleanupError: TransferError,
    ) {

        if (originalFailure != null) {

            cleanupError.cause?.let {

                originalFailure.addSuppressed(it)

            }

        } else {

            transferStateStore.reportTransferError(transferError = cleanupError)

        }

    }

    // 发现代次隔离与领域错误
    /**
     * 检查结果是否仍属于当前运行中的发现会话，隔离关闭与网络切换前的任务。
     *
     * @param expectedDiscoveryGeneration 异步任务启动时捕获的代次，用于隔离停止或网络切换前的任务。
     * @return 发现仍开启且当前代次一致时为 true，否则为 false；检查由生命周期锁保护。
     */
    private fun isCurrentDiscoveryGeneration(
        expectedDiscoveryGeneration: Long
    ): Boolean =
        synchronized(discoveryLifecycleLock) {

            isDiscoveryEnabled && activeDiscoveryGeneration == expectedDiscoveryGeneration

        }

    /**
     * 仅将仍属于当前网络的后台失败发布给界面，旧任务结束时不污染新会话。
     *
     * @param expectedDiscoveryGeneration 失败任务原本所属的代次，只有仍为当前代次才发布错误。
     * @param transferError 要交给上层交互展示的领域失败，过期任务的失败直接忽略。
     */
    private fun reportDiscoveryErrorIfCurrent(
        expectedDiscoveryGeneration: Long,
        transferError: TransferError,
    ) {

        synchronized(discoveryLifecycleLock) {

            if (isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) {

                transferStateStore.reportTransferError(transferError = transferError)

            }

        }

    }

    /**
     * 为发现、网络监听和资源释放构造包含原始原因的领域失败。
     *
     * @param message 当前发现、网络监听或资源释放步骤的具体失败说明。
     * @param cause 原始平台原因，可为 null；存在时保留完整链路供诊断。
     * @return 标题统一为“设备发现失败”并保留指定消息及原因的 TransferError。
     */
    private fun createDiscoveryError(
        message: String,
        cause: Throwable?,
    ): TransferError = TransferError(
        message = message,
        cause = cause,
        title = "设备发现失败",
    )

}
