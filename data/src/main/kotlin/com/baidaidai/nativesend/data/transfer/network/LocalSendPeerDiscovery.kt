package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.flatten
import com.github.michaelbull.result.onErr
import com.github.michaelbull.result.onOk
import java.io.IOException
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import kotlinx.coroutines.CompletableJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * 负责 UDP 设备公告、设备保鲜和网络切换重建，不参与文件会话审批或收发。
 *
 * @param context 取得应用 Context、连接管理器和 Wi-Fi 组播锁，不保留界面 Context。
 * @param applicationScope 作为每轮独立发现 SupervisorJob 的父作用域，引擎停止时会撤销该轮全部任务。
 * @param protocolCodec 编解码本机公告和对端设备身份，不处理文件正文。
 * @param httpTransport 接到请求回应的公告后注册设备，以实际握手身份完善发现信息。
 * @param transferStateStore 更新设备列表、本机地址及独立发现错误事件。
 * @param loadLocalCertificateFingerprint 每次处理公告时读取本机指纹，排除自身发出的报文。
 * @param networkAddressResolver 查询当前 IPv4 地址及可参与组播的网卡，网络切换后重新计算。
 */
internal class LocalSendPeerDiscovery(
    context: Context,
    private val applicationScope: CoroutineScope,
    private val protocolCodec: LocalSendProtocolCodec,
    private val httpTransport: LocalSendHttpTransport,
    private val transferStateStore: LocalSendTransferStateStore,
    private val loadLocalCertificateFingerprint: () -> String,
    private val networkAddressResolver: LocalNetworkAddressResolver,
) {

    // 发现会话与网络变更
    private val applicationContext = context.applicationContext
    private val discoveryLifecycleLock = Any()
    private var isDiscoveryEnabled = false
    private var activeDiscoveryGeneration = 0L
    private var discoverySessionJob: CompletableJob? = null
    private var discoveryCoroutineScope: CoroutineScope? = null
    private var networkRebuildJob: Job? = null
    private var networkConnectivityManager: ConnectivityManager? = null
    private var localSendNetworkCallback: LocalSendNetworkCallback? = null

    // 组播资源与周期任务
    private var discoveryMulticastSocket: MulticastSocket? = null
    private var wifiMulticastLock: WifiManager.MulticastLock? = null
    private var multicastReceiveJob: Job? = null
    private var periodicAnnouncementJob: Job? = null

    // 发现启动、停止与主动刷新
    /** 启动独立发现会话、网络监听和周期公告，组播不可用时仍保留手动 HTTP 注册能力。 */
    fun startDiscovery() {

        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法启动附近设备发现，可尝试手动连接设备",
                    cause = error,
                )

            },
        ) {

            synchronized(discoveryLifecycleLock) {

                if (isDiscoveryEnabled) return@synchronized null
                isDiscoveryEnabled = true
                activeDiscoveryGeneration += 1
                val discoveryJob = SupervisorJob(parent = applicationScope.coroutineContext[Job])
                val discoveryScope = CoroutineScope(context = applicationScope.coroutineContext + discoveryJob)
                discoverySessionJob = discoveryJob
                discoveryCoroutineScope = discoveryScope
                registerNetworkChanges()
                startMulticastReception(discoveryScope = discoveryScope)
                periodicAnnouncementJob = launchPeriodicAnnouncements(discoveryScope = discoveryScope)
                activeDiscoveryGeneration

            }

        }
            .onOk { startedDiscoveryGeneration ->

                if (startedDiscoveryGeneration != null) {

                    announceLocalDevice(
                        expectedDiscoveryGeneration = startedDiscoveryGeneration,
                        shouldRequestPeerResponses = true,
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
                networkRebuildJob?.cancel()
                networkRebuildJob = null
                periodicAnnouncementJob?.cancel()
                periodicAnnouncementJob = null
                discoverySessionJob?.cancel()
                discoverySessionJob = null
                discoveryCoroutineScope = null
                unregisterNetworkChanges()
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

            refreshPeerAddressesAndAnnounce()

        }

    }

    // 系统网络监听与重建
    /** 注册命名的系统网络回调，实际地址查询和套接字重建合并到发现协程。 */
    private fun registerNetworkChanges() {

        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法监听网络变化",
                    cause = error,
                )

            },
        ) {

            val connectivityManager = applicationContext.getSystemService(ConnectivityManager::class.java)
                ?: return@catchingResult
            val monitoredDiscoverySession = discoverySessionJob ?: return@catchingResult
            val networkCallback = LocalSendNetworkCallback(
                onNetworkChanged = {

                    scheduleNetworkRebuild(expectedDiscoverySession = monitoredDiscoverySession)

                },
            )
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
            networkConnectivityManager = connectivityManager
            localSendNetworkCallback = networkCallback

        }
            .onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }

    }

    /** 撤销成功注册的网络监听，失败也清除本地引用，避免旧回调触发新发现会话。 */
    private fun unregisterNetworkChanges() {

        val registeredNetworkCallback = localSendNetworkCallback
        val registeredConnectivityManager = networkConnectivityManager
        localSendNetworkCallback = null
        networkConnectivityManager = null
        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法注销网络监听",
                    cause = error,
                )

            },
        ) {

            if (registeredNetworkCallback != null) {

                registeredConnectivityManager?.unregisterNetworkCallback(registeredNetworkCallback)

            }

        }
            .onErr { transferError ->

                transferStateStore.reportTransferError(transferError = transferError)

            }

    }

    /**
     * 取消尚未执行的重建，把连续网络事件合并为最后一次事件后的 400 毫秒更新。
     *
     * @param expectedDiscoverySession 网络回调注册时捕获的发现 Job，必须仍是当前会话才取消旧重建并安排 400 毫秒后的重建。
     */
    private fun scheduleNetworkRebuild(
        expectedDiscoverySession: Job
    ) {

        synchronized(discoveryLifecycleLock) {

            if (!isDiscoveryEnabled || discoverySessionJob !== expectedDiscoverySession) return
            val activeDiscoveryScope = discoveryCoroutineScope ?: return
            networkRebuildJob?.cancel()
            networkRebuildJob = activeDiscoveryScope.launch(context = Dispatchers.IO) {

                delay(timeMillis = 400)
                rebuildDiscoveryForCurrentNetwork(expectedDiscoverySession = expectedDiscoverySession)

            }

        }

    }

    /**
     * 地址查询完成后确认发现会话仍属于预期代次，再清除旧设备并重建组播接口。
     *
     * @param expectedDiscoverySession 安排重建时的会话标识；地址查询后再次校验，防止已停止任务清空新设备或重建新一轮资源。
     */
    private fun rebuildDiscoveryForCurrentNetwork(
        expectedDiscoverySession: Job
    ) {

        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "网络变化后无法恢复设备发现",
                    cause = error,
                )

            },
        ) {

            val currentIpAddress = networkAddressResolver.resolveLocalIpAddress()
            synchronized(discoveryLifecycleLock) {

                if (!isDiscoveryEnabled || discoverySessionJob !== expectedDiscoverySession) return@synchronized null
                val activeDiscoveryScope = discoveryCoroutineScope ?: return@synchronized null
                activeDiscoveryGeneration += 1
                releaseMulticastResources()
                transferStateStore.clearDiscoveredPeers(localIpAddress = currentIpAddress)
                startMulticastReception(discoveryScope = activeDiscoveryScope)
                activeDiscoveryGeneration

            }

        }
            .onOk { rebuiltDiscoveryGeneration ->

                if (rebuiltDiscoveryGeneration != null) {

                    announceLocalDevice(
                        expectedDiscoveryGeneration = rebuiltDiscoveryGeneration,
                        shouldRequestPeerResponses = true,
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
            val multicastSocket = MulticastSocket(null)
            discoveryMulticastSocket = multicastSocket
            multicastSocket.reuseAddress = true
            multicastSocket.bind(InetSocketAddress(LOCAL_SEND_DISCOVERY_PORT))
            multicastSocket.timeToLive = 1
            joinMulticastInterfaces(multicastSocket = multicastSocket)
                .onOk {

                    val receiverDiscoveryGeneration = activeDiscoveryGeneration
                    multicastReceiveJob = discoveryScope.launch(context = Dispatchers.IO) {

                        receivePeerAnnouncements(
                            multicastSocket = multicastSocket,
                            expectedDiscoveryGeneration = receiverDiscoveryGeneration,
                        )

                    }

                }

        }
            .flatten()
            .onErr { transferError ->

                releaseMulticastResources(originalFailure = transferError.cause)
                transferStateStore.reportTransferError(transferError = transferError)

            }

    }

    /**
     * 尝试所有可用网卡；单接口失败不影响其他接口，全失败时保留首个原因及其他失败。
     *
     * @param multicastSocket 已绑定发现端口的监听套接字，逐个尝试加入可用网卡上的 LocalSend 组播组。
     * @return 至少一个网卡加入成功即为 Ok；全部失败或没有可用网卡为 Err，保留首个加入原因及附加原因。
     */
    private fun joinMulticastInterfaces(
        multicastSocket: MulticastSocket
    ): Result<Unit, TransferError> {

        var hasJoinedMulticastGroup = false
        var firstJoinError: TransferError? = null
        val multicastGroupAddress = InetSocketAddress(
            LOCAL_SEND_MULTICAST_ADDRESS,
            LOCAL_SEND_DISCOVERY_PORT,
        )
        networkAddressResolver
            .listMulticastNetworkInterfaces()
            .forEach { multicastNetworkInterface ->

                catchingResult(
                    mapError = { error ->

                        createDiscoveryError(
                            message = "无法在网卡 ${multicastNetworkInterface.name} 加入组播",
                            cause = error,
                        )

                    },
                ) {

                    multicastSocket.joinGroup(
                        multicastGroupAddress,
                        multicastNetworkInterface,
                    )

                }
                    .onOk {

                        hasJoinedMulticastGroup = true

                    }
                    .onErr { transferError ->

                        if (firstJoinError == null) {

                            firstJoinError = transferError

                        } else {

                            transferError.cause?.let {

                                firstJoinError?.cause?.addSuppressed(it)

                            }

                        }

                    }

            }
        return if (hasJoinedMulticastGroup) {

            Ok(value = Unit)

        } else {

            Err(
                error = createDiscoveryError(
                    message = "没有可用于组播发现的网络接口，可尝试手动连接设备",
                    cause = firstJoinError?.cause,
                ),
            )

        }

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
        val remoteCertificateFingerprint = remoteDeviceInfo.optString("fingerprint")
        val localCertificateFingerprint = loadLocalCertificateFingerprint()
        if (remoteCertificateFingerprint.isBlank() ||
            normalizedFingerprint(value = remoteCertificateFingerprint) == localCertificateFingerprint
        ) {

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
                localCertificateFingerprint = localCertificateFingerprint,
            )
            if (remoteDeviceInfo.optBoolean(
                    "announce",
                    false,
                )
            ) {

                registerAnnouncingPeer(
                    discoveredPeer = discoveredPeer,
                    localCertificateFingerprint = localCertificateFingerprint,
                    expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                )

            }

        }

    }

    /**
     * 用 HTTP 交换实际设备证书信息；注册失败时通过 announce=false 的组播消息回退回复。
     *
     * @param discoveredPeer 从公告解码的设备，以其地址发起 HTTP 注册，成功后用真实身份替换公告信息。
     * @param localCertificateFingerprint 本次公告处理时读取的本机指纹，用于记录注册结果时继续排除自身。
     * @param expectedDiscoveryGeneration 发起注册时的网络代次；注册完成后只允许当前代次更新列表或上报错误。
     */
    private fun registerAnnouncingPeer(
        discoveredPeer: Peer,
        localCertificateFingerprint: String,
        expectedDiscoveryGeneration: Long,
    ) {

        val activeDiscoveryScope = discoveryCoroutineScope ?: return
        activeDiscoveryScope.launch(context = Dispatchers.IO) {

            val registrationResult = httpTransport.registerPeerWithDeviceInfo(targetPeer = discoveredPeer)
            synchronized(discoveryLifecycleLock) {

                if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return@synchronized
                registrationResult.onOk { registeredPeer ->

                    transferStateStore.rememberDiscoveredPeer(
                        discoveredPeer = registeredPeer,
                        localCertificateFingerprint = localCertificateFingerprint,
                    )

                }

            }
            registrationResult.onErr { transferError ->

                reportDiscoveryErrorIfCurrent(
                    expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                    transferError = transferError,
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

            while (isActive) {

                delay(timeMillis = LOCAL_SEND_DISCOVERY_INTERVAL_MILLIS)
                refreshPeerAddressesAndAnnounce()

            }

        }

    /** 在锁外查询平台地址，再按发现代次原子更新列表，防止停止后写回旧网络信息。 */
    private fun refreshPeerAddressesAndAnnounce() {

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

            val localIpAddress = networkAddressResolver.resolveLocalIpAddress()
            synchronized(discoveryLifecycleLock) {

                if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = discoveryGeneration)) return@synchronized
                transferStateStore.refreshDiscoveredPeers(localIpAddress = localIpAddress)

            }
            announceLocalDevice(
                expectedDiscoveryGeneration = discoveryGeneration,
                shouldRequestPeerResponses = true,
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
     * 使用独立临时套接字发布本机信息，避免与阻塞接收共享 DatagramSocket 监视器。
     *
     * @param expectedDiscoveryGeneration 公告所属网络代次，发送前及每个网卡发送前均确认仍有效。
     * @param shouldRequestPeerResponses true 将 announce 设为 true 请求其他设备注册回应；false 仅回应自身信息以避免相互循环。
     */
    private fun announceLocalDevice(
        expectedDiscoveryGeneration: Long,
        shouldRequestPeerResponses: Boolean,
    ) {

        if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return
        val hasActiveMulticastSocket = synchronized(discoveryLifecycleLock) {

            discoveryMulticastSocket != null

        }
        if (!hasActiveMulticastSocket) return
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
            MulticastSocket()
                .use { announcementSocket ->

                    announcementSocket.timeToLive = 1
                    val multicastAddress = InetAddress.getByName(LOCAL_SEND_MULTICAST_ADDRESS)
                    var hasSentAnnouncement = false
                    var firstAnnouncementError: TransferError? = null
                    networkAddressResolver
                        .listMulticastNetworkInterfaces()
                        .forEach { multicastNetworkInterface ->

                            if (!isCurrentDiscoveryGeneration(expectedDiscoveryGeneration = expectedDiscoveryGeneration)) return@forEach
                            catchingResult(
                                mapError = { error ->

                                    createDiscoveryError(
                                        message = "无法在网卡 ${multicastNetworkInterface.name} 发布设备信息",
                                        cause = error,
                                    )

                                },
                            ) {

                                announcementSocket.networkInterface = multicastNetworkInterface
                                announcementSocket.send(
                                    DatagramPacket(
                                        announcementBytes,
                                        announcementBytes.size,
                                        multicastAddress,
                                        LOCAL_SEND_DISCOVERY_PORT,
                                    ),
                                )

                            }
                                .onOk {

                                    hasSentAnnouncement = true

                                }
                                .onErr { transferError ->

                                    if (firstAnnouncementError == null) {

                                        firstAnnouncementError = transferError

                                    } else {

                                        transferError.cause?.let {

                                            firstAnnouncementError?.cause?.addSuppressed(it)

                                        }

                                    }

                                }

                        }
                    if (!hasSentAnnouncement) {

                        reportDiscoveryErrorIfCurrent(
                            expectedDiscoveryGeneration = expectedDiscoveryGeneration,
                            transferError = createDiscoveryError(
                                message = "没有可用于发送设备发现消息的网络接口",
                                cause = firstAnnouncementError?.cause,
                            ),
                        )

                    }

                }

        }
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

        multicastReceiveJob?.cancel()
        multicastReceiveJob = null
        val closingMulticastSocket = discoveryMulticastSocket
        val releasingMulticastLock = wifiMulticastLock
        discoveryMulticastSocket = null
        wifiMulticastLock = null
        catchingResult(
            mapError = { error ->

                createDiscoveryError(
                    message = "无法关闭设备发现连接",
                    cause = error,
                )

            },
        ) {

            closingMulticastSocket?.close()

        }
            .onErr { cleanupError ->

                preserveDiscoveryCleanupError(
                    originalFailure = originalFailure,
                    cleanupError = cleanupError,
                )

            }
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
