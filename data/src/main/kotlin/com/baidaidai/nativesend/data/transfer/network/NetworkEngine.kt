package com.baidaidai.nativesend.data.transfer.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.error.TransferError
import com.baidaidai.nativesend.domain.transfer.model.Direction
import com.baidaidai.nativesend.domain.transfer.model.IncomingRequest
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState
import com.baidaidai.nativesend.domain.transfer.model.TransferStatus
import com.github.michaelbull.result.Err
import com.github.michaelbull.result.Ok
import com.github.michaelbull.result.Result
import com.github.michaelbull.result.getOrElse
import com.github.michaelbull.result.onErr
import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import org.json.JSONObject

/** Native implementation of the LocalSend v2 upload protocol. No cloud or external service is used. */
class NetworkEngine(
    private val context: Context,
    private val applicationScope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(TransferState())
    val state: StateFlow<TransferState> = mutableState.asStateFlow()
    private val receivedFileEvents = Channel<TransferRecord>(Channel.UNLIMITED)
    val receivedFiles = receivedFileEvents.receiveAsFlow()

    @Volatile private var settings = AppSettings()
    @Volatile private var identity: LocalIdentity? = null
    private var server: NanoHTTPD? = null
    private var multicast: MulticastSocket? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var discoveryJob: Job? = null
    private var maintenanceJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val lifecycleLock = Any()
    private val receiveLock = Any()
    private val sessions = ConcurrentHashMap<String, ReceiveSession>()
    private val outgoing = ConcurrentHashMap<String, OutgoingSession>()
    private val clients = ConcurrentHashMap<String, OkHttpClient>()
    private val receiveStorage = ReceiveStorage(context = context)

    private class ReceiveSession(
        val id: String,
        val peer: Peer,
        val files: Map<String, SharedFile>,
        val checksums: Map<String, String>,
        val tokens: Map<String, String>,
        val answer: CompletableDeferred<Boolean> = CompletableDeferred(),
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val uploading: MutableSet<String> = ConcurrentHashMap.newKeySet(),
        val completed: MutableSet<String> = ConcurrentHashMap.newKeySet(),
        val activeStreams: MutableSet<InputStream> = ConcurrentHashMap.newKeySet(),
        @Volatile var touchedAt: Long = System.currentTimeMillis(),
    )

    private class OutgoingSession(
        val id: String,
        val peer: Peer,
    ) {
        val cancelled = AtomicBoolean(false)
        val calls: MutableSet<Call> = ConcurrentHashMap.newKeySet()

        @Volatile var remoteId: String? = null
    }

    suspend fun start(settings: AppSettings): Result<Unit, TransferError> {
        var ownedListener: ProtocolServer? = null
        return try {
            withContext(Dispatchers.IO) {
                synchronized(lifecycleLock) {
                    this@NetworkEngine.settings = settings
                    if (server != null) return@synchronized Ok(value = Unit)
                    var isStarted = false
                    try {
                        val deviceIdentity = localIdentity()
                        val listener = ProtocolServer(port = settings.port)
                        ownedListener = listener
                        server = listener
                        listener.makeSecure(
                            deviceIdentity.sslContext.serverSocketFactory,
                            deviceIdentity.sslContext.supportedSSLParameters.protocols
                                .filter { it == "TLSv1.2" || it == "TLSv1.3" }
                                .toTypedArray(),
                        )
                        listener.start(
                            300_000,
                            true,
                        )
                        mutableState.update {
                            it.copy(
                                isRunning = true,
                                fingerprint = deviceIdentity.fingerprint,
                                localIp = localAddress(),
                                error = null,
                            )
                        }
                        startDiscovery()
                        monitorNetwork()
                        isStarted = true
                        Ok(value = Unit)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        val failure = TransferError(
                            message = "无法启动局域网服务：${error.message ?: "端口可能被占用"}",
                            cause = error,
                        )
                        mutableState.update {
                            it.copy(
                                isRunning = false,
                                error = failure.message,
                            )
                        }
                        Err(error = failure)
                    } finally {
                        if (!isStarted) stop()
                    }
                }
            }
        } catch (error: CancellationException) {
            synchronized(lifecycleLock) {
                if (ownedListener != null && server === ownedListener) stop()
            }
            throw error
        }
    }

    private fun localIdentity(): LocalIdentity = synchronized(lifecycleLock) {
        identity ?: LocalIdentity(context = context).also { identity = it }
    }

    fun stop() {
        synchronized(lifecycleLock) {
            networkCallback?.let { callback ->
                catchingResult(
                    mapError = { error -> error },
                ) {
                    (
                        context.getSystemService(
                            Context.CONNECTIVITY_SERVICE,
                        ) as ConnectivityManager
                        ).unregisterNetworkCallback(callback)
                }
            }
            networkCallback = null
            discoveryJob?.cancel()
            maintenanceJob?.cancel()
            multicast?.close()
            multicast = null
            multicastLock?.let { if (it.isHeld) it.release() }
            multicastLock = null
            sessions.values.toList().forEach { cancelReceive(session = it) }
            outgoing.values.forEach { batch ->
                batch.cancelled.set(true)
                batch.calls.forEach { it.cancel() }
            }
            server?.stop()
            server = null
            mutableState.update { current ->
                current.copy(
                    isRunning = false,
                    incoming = null,
                    peers = emptyList(),
                    transfers =
                    current.transfers.map {
                        if (it.status.isActive()) it.copy(status = TransferStatus.Cancelled) else it
                    },
                )
            }
        }
    }

    fun updateSettings(settings: AppSettings) {
        val old = this.settings
        synchronized(receiveLock) {
            this.settings = settings
            // The same lock is used when publishing a new approval request, so enabling
            // automatic reception cannot miss a request arriving at the same moment.
            sessions.values.filter { !it.answer.isCompleted }.forEach { session ->
                when {
                    !settings.isReceiveEnabled ->
                        respond(
                            requestId = session.id,
                            accept = false,
                        )
                    settings.shouldSaveAutomatically ->
                        respond(
                            requestId = session.id,
                            accept = true,
                        )
                }
            }
        }
        if (old.port != settings.port && server != null) {
            applicationScope.launch(Dispatchers.IO) {
                stop()
                start(settings = settings)
            }
        } else if (old.alias != settings.alias) {
            refresh()
        }
    }

    fun refresh() {
        applicationScope.launch(Dispatchers.IO) {
            mutableState.update {
                it.copy(
                    localIp = localAddress(),
                    peers =
                    it.peers.filter { peer ->
                        System.currentTimeMillis() -
                            peer.lastSeen <
                            180_000
                    },
                )
            }
            announce(announce = true)
        }
    }

    private fun monitorNetwork() {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = reconnectDiscovery()

                override fun onLost(network: Network) = reconnectDiscovery()

                override fun onLinkPropertiesChanged(
                    network: Network,
                    linkProperties: LinkProperties,
                ) = reconnectDiscovery()
            }
        catchingResult(
            mapError = { error -> error },
        ) {
            connectivityManager.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }
    }

    private fun reconnectDiscovery() {
        applicationScope.launch(Dispatchers.IO) {
            delay(400)
            synchronized(lifecycleLock) {
                if (server == null) return@synchronized
                discoveryJob?.cancel()
                maintenanceJob?.cancel()
                multicast?.close()
                multicast = null
                multicastLock?.let { if (it.isHeld) it.release() }
                multicastLock = null
                mutableState.update {
                    it.copy(
                        localIp = localAddress(),
                        peers = emptyList(),
                    )
                }
                startDiscovery()
            }
        }
    }

    private fun startDiscovery() {
        try {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock =
                wifi?.createMulticastLock("NativeSend-discovery")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            val socket =
                MulticastSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(DISCOVERY_PORT))
                    timeToLive = 1
                }
            val group =
                InetSocketAddress(
                    GROUP,
                    DISCOVERY_PORT,
                )
            networkInterfaces().forEach { network ->
                catchingResult(
                    mapError = { error -> error },
                ) {
                    socket.joinGroup(
                        group,
                        network,
                    )
                }
            }
            multicast = socket
            discoveryJob =
                applicationScope.launch(Dispatchers.IO) {
                    val buffer = ByteArray(65_507)
                    while (isActive && !socket.isClosed) {
                        try {
                            val packet =
                                DatagramPacket(
                                    buffer,
                                    buffer.size,
                                )
                            socket.receive(packet)
                            val body =
                                JSONObject(
                                    String(
                                        packet.data,
                                        packet.offset,
                                        packet.length,
                                        Charsets.UTF_8,
                                    ),
                                )
                            val fingerprint = body.optString("fingerprint")
                            if (fingerprint.isBlank() ||
                                normalizedFingerprint(value = fingerprint) == identity?.fingerprint
                            ) {
                                continue
                            }
                            val peer =
                                parsePeer(
                                    json = body,
                                    ip = packet.address.hostAddress ?: continue,
                                )
                            remember(peer = peer)
                            if (
                                body.optBoolean(
                                    "announce",
                                    false,
                                )
                            ) {
                                applicationScope.launch(Dispatchers.IO) {
                                    catchingResult(
                                        mapError = { error -> error },
                                    ) {
                                        register(peer = peer)
                                    }.onErr { announce(announce = false) }
                                }
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            if (socket.isClosed) break
                        }
                    }
                }
            announce(announce = true)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Manual IP registration remains usable on networks and devices which prohibit multicast.
            multicast?.close()
            multicast = null
            multicastLock?.let { if (it.isHeld) it.release() }
            multicastLock = null
        }
        maintenanceJob =
            applicationScope.launch(Dispatchers.IO) {
                while (isActive) {
                    delay(30_000)
                    val now = System.currentTimeMillis()
                    mutableState.update {
                        it.copy(
                            localIp = localAddress(),
                            peers = it.peers.filter { p -> now - p.lastSeen < 180_000 },
                        )
                    }
                    sessions.values.filter { now - it.touchedAt > 300_000 }.forEach { cancelReceive(session = it) }
                    announce(announce = true)
                }
            }
    }

    private fun announce(announce: Boolean) {
        if (multicast == null) return
        val bytes =
            ownInfo()
                .put(
                    "announce",
                    announce,
                ).toString()
                .toByteArray()
        // Android DatagramSocket.receive can hold the socket monitor while blocked. Sending and
        // changing interfaces on that same socket can deadlock startup and network reconnection.
        // Announcements use their own ephemeral socket; our advertised port is carried in JSON.
        catchingResult(
            mapError = { error -> error },
        ) {
            MulticastSocket().use { sender ->
                sender.timeToLive = 1
                val destination = InetAddress.getByName(GROUP)
                networkInterfaces().forEach { network ->
                    catchingResult(
                        mapError = { error -> error },
                    ) {
                        sender.networkInterface = network
                        sender.send(
                            DatagramPacket(
                                bytes,
                                bytes.size,
                                destination,
                                DISCOVERY_PORT,
                            ),
                        )
                    }
                }
            }
        }
    }

    suspend fun registerPeer(address: String) =
        withContext(Dispatchers.IO) {
            try {
                val input = address.trim()
                require(input.isNotBlank()) { "请输入设备 IP 地址" }
                val hasScheme = input.contains("://")
                val parsed =
                    (if (hasScheme) input else "https://$input").toHttpUrlOrNull()
                        ?: error("地址格式不正确，例如 192.168.1.8:53317")
                require(
                    parsed.scheme in
                        setOf(
                            "http",
                            "https",
                        ) && parsed.encodedPath == "/" && parsed.username.isEmpty() &&
                        parsed.password.isEmpty(),
                ) { "请输入设备地址，而非文件链接" }
                val port = if (parsed.port == 443 || parsed.port == 80) DISCOVERY_PORT else parsed.port
                val peer = Peer(
                    fingerprint = "",
                    alias = input,
                    ip = parsed.host,
                    port = port,
                    protocol = parsed.scheme,
                )
                try {
                    register(peer = peer)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    if (hasScheme) throw error
                    register(peer = peer.copy(protocol = "http"))
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                val message = "连接失败：${error.message ?: "请确认两台设备在同一局域网且 LocalSend 已打开"}"
                throw IOException(
                    message,
                    error,
                )
            }
        }

    private suspend fun register(peer: Peer): Peer {
        val request =
            Request
                .Builder()
                .url(
                    url(
                        peer = peer,
                        route = "register",
                    ),
                ).post(ownInfo().toString().toRequestBody(JSON_TYPE))
                .build()
        val found = awaitResponse(
            call = client(
                peer = peer,
                discovery = peer.fingerprint.isBlank(),
            ).newCall(request),
            readResponse = { response ->
                check(response.isSuccessful) { "设备返回 ${response.code}" }
                val body = responseJson(response = response)
                val actualFingerprint =
                    response.handshake
                        ?.peerCertificates
                        ?.firstOrNull()
                        ?.let { certificateFingerprint(certificate = it) }
                parsePeer(
                    json = body,
                    ip = peer.ip,
                    defaultPort = peer.port,
                    defaultProtocol = peer.protocol,
                ).let { if (actualFingerprint != null) it.copy(fingerprint = actualFingerprint) else it }
            },
        )
        remember(peer = found)
        return found
    }

    private fun remember(peer: Peer) {
        if (normalizedFingerprint(value = peer.fingerprint) == identity?.fingerprint) return
        mutableState.update { current ->
            current.copy(
                peers =
                (current.peers.filterNot { it.id == peer.id || (it.ip == peer.ip && it.port == peer.port) } + peer)
                    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.alias }),
            )
        }
    }

    suspend fun send(
        peer: Peer,
        files: List<SharedFile>,
        pin: String? = null,
    ): Result<Unit, TransferError> = withContext(Dispatchers.IO) {
        if (files.isEmpty()) {
            val failure = TransferError(message = "请先选择要发送的文件")
            return@withContext Err(error = failure)
        }
        var activeBatch: OutgoingSession? = null
        try {
            val target = if (peer.protocol == "https" && peer.fingerprint.isBlank()) register(peer = peer) else peer
            val batch = OutgoingSession(
                id = UUID.randomUUID().toString(),
                peer = target,
            )
            activeBatch = batch
            outgoing[batch.id] = batch
            files.forEach { file ->
                addRecord(
                    record = TransferRecord(
                        id = "${batch.id}:${file.id}",
                        fileName = file.name,
                        peerName = peer.alias,
                        direction = Direction.Send,
                        totalBytes = file.size.coerceAtLeast(0),
                        mimeType = file.mimeType,
                    ),
                )
            }
            require(files.all { it.size >= 0 }) { "无法确定文件大小，请将文件保存到本地后重试" }
            var partialFailure: TransferError? = null
            val metadata = JSONObject()
            files.forEach { file ->
                val entry =
                    JSONObject()
                        .put(
                            "id",
                            file.id,
                        ).put(
                            "fileName",
                            file.name,
                        ).put(
                            "size",
                            file.size,
                        ).put(
                            "fileType",
                            file.mimeType,
                        )
                file.text?.takeIf { it.toByteArray(Charsets.UTF_8).size <= 16_384 }?.let {
                    entry.put(
                        "preview",
                        it,
                    )
                }
                metadata.put(
                    file.id,
                    entry,
                )
            }
            var prepareUrl =
                url(
                    peer = target,
                    route = "prepare-upload",
                )
            if (!pin.isNullOrBlank()) {
                prepareUrl =
                    prepareUrl
                        .newBuilder()
                        .addQueryParameter(
                            "pin",
                            pin,
                        ).build()
            }
            val request =
                Request
                    .Builder()
                    .url(prepareUrl)
                    .post(
                        JSONObject()
                            .put(
                                "info",
                                ownInfo(),
                            ).put(
                                "files",
                                metadata,
                            ).toString()
                            .toRequestBody(JSON_TYPE),
                    ).build()
            val prepared =
                execute(
                    batch = batch,
                    request = request,
                    readResponse = { response ->
                        when (response.code) {
                            204 -> null
                            401 -> throw TransferException(
                                message = "对方需要 PIN，请在设备菜单中输入 PIN 后重试",
                                status = TransferStatus.Rejected,
                            )
                            403 -> throw TransferException(
                                message = "对方拒绝了此次传输",
                                status = TransferStatus.Rejected,
                            )
                            409 -> throw TransferException(
                                message = "对方正在处理其他传输，请稍后再试",
                                status = TransferStatus.Rejected,
                            )
                            else -> {
                                check(response.isSuccessful) { "准备传输失败（${response.code}）" }
                                responseJson(response = response)
                            }
                        }
                    },
                )
            checkCancelled(batch = batch)
            if (prepared == null) {
                files.forEach { file ->
                    updateRecord(id = "${batch.id}:${file.id}") {
                        it.copy(
                            status = TransferStatus.Completed,
                            transferredBytes = file.size,
                        )
                    }
                }
                return@withContext Ok(value = Unit)
            }
            val tokens = prepared.getJSONObject("files")
            batch.remoteId = prepared.getString("sessionId")
            for (file in files) {
                val id = "${batch.id}:${file.id}"
                checkCancelled(batch = batch)
                if (!tokens.has(file.id)) {
                    val message = "对方未接收此文件"
                    if (partialFailure == null) partialFailure = TransferError(message = message)
                    updateRecord(id = id) {
                        it.copy(
                            status = TransferStatus.Rejected,
                            error = message,
                        )
                    }
                    continue
                }
                val uploadUrl =
                    url(
                        peer = target,
                        route = "upload",
                    ).newBuilder()
                        .addQueryParameter(
                            "sessionId",
                            batch.remoteId,
                        ).addQueryParameter(
                            "fileId",
                            file.id,
                        ).addQueryParameter(
                            "token",
                            tokens.getString(file.id),
                        ).build()
                updateRecord(id = id) { it.copy(status = TransferStatus.Transferring) }
                val body =
                    object : RequestBody() {
                        override fun contentType() = try {
                            file.mimeType.toMediaType()
                        } catch (_: IllegalArgumentException) {
                            null
                        }

                        override fun contentLength() = file.size

                        override fun writeTo(sink: BufferedSink) {
                            source(file = file).use { input ->
                                val bytes = ByteArray(65_536)
                                var sent = 0L
                                var lastUpdate = 0L
                                while (true) {
                                    checkCancelled(batch = batch)
                                    val count = input.read(bytes)
                                    if (count < 0) break
                                    if (count == 0) continue
                                    sent += count
                                    if (sent > file.size) throw IOException("文件大小已改变，请重新选择")
                                    sink.write(
                                        bytes,
                                        0,
                                        count,
                                    )
                                    val now = System.currentTimeMillis()
                                    if (now - lastUpdate > 100 || sent == file.size) {
                                        updateRecord(id = id) { it.copy(transferredBytes = sent) }
                                        lastUpdate = now
                                    }
                                }
                                if (sent != file.size) throw IOException("文件内容不完整，请重新选择")
                            }
                        }
                    }
                execute(
                    batch = batch,
                    request =
                    Request
                        .Builder()
                        .url(uploadUrl)
                        .post(body)
                        .build(),
                    readResponse = { response ->
                        check(response.isSuccessful) { "文件发送失败（${response.code}）" }
                    },
                )
                checkCancelled(batch = batch)
                updateRecord(id = id) {
                    it.copy(
                        status = TransferStatus.Completed,
                        transferredBytes = file.size,
                    )
                }
            }
            partialFailure?.let { Err(error = it) } ?: Ok(value = Unit)
        } catch (error: CancellationException) {
            activeBatch?.cancelled?.set(true)
            failOutgoing(
                batch = activeBatch,
                status = TransferStatus.Cancelled,
                error = error,
            )
            throw error
        } catch (error: Exception) {
            val status =
                if (activeBatch?.cancelled?.get() == true) {
                    TransferStatus.Cancelled
                } else {
                    (error as? TransferException)?.status
                        ?: TransferStatus.Failed
                }
            failOutgoing(
                batch = activeBatch,
                status = status,
                error = error,
            )
            if (status == TransferStatus.Cancelled) {
                Ok(value = Unit)
            } else {
                Err(
                    error = TransferError(
                        message = error.message ?: "发送失败",
                        cause = error,
                    ),
                )
            }
        } finally {
            activeBatch?.let { batch ->
                batch.calls.forEach { it.cancel() }
                batch.calls.clear()
                outgoing.remove(batch.id)
            }
        }
    }

    private fun failOutgoing(
        batch: OutgoingSession?,
        status: TransferStatus,
        error: Throwable,
    ) {
        mutableState.update { current ->
            current.copy(
                transfers = current.transfers.map { record ->
                    if (batch != null && record.id.startsWith("${batch.id}:") && record.status.isActive()) {
                        record.copy(
                            status = status,
                            error = if (status == TransferStatus.Cancelled) null else error.message,
                        )
                    } else {
                        record
                    }
                },
            )
        }
        batch?.let {
            it.calls.forEach { call -> call.cancel() }
            applicationScope.launch(Dispatchers.IO) { cancelRemote(batch = it) }
        }
    }

    private fun responseJson(response: okhttp3.Response): JSONObject {
        val body = response.body ?: throw IOException("设备没有返回信息")
        if (body.contentLength() > 1_048_576) throw IOException("设备返回的元数据过大")
        val output = ByteArrayOutputStream()
        body.byteStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > 1_048_576) throw IOException("设备返回的元数据过大")
                output.write(
                    buffer,
                    0,
                    count,
                )
            }
        }
        return JSONObject(output.toString("UTF-8"))
    }

    private suspend fun <Value> execute(
        batch: OutgoingSession,
        request: Request,
        readResponse: (Response) -> Value,
    ): Value {
        checkCancelled(batch = batch)
        val call = client(peer = batch.peer).newCall(request)
        batch.calls.add(call)
        return try {
            checkCancelled(batch = batch)
            awaitResponse(
                call = call,
                readResponse = readResponse,
            )
        } finally {
            batch.calls.remove(call)
        }
    }

    private suspend fun <Value> awaitResponse(
        call: Call,
        readResponse: (Response) -> Value,
    ): Value = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(
                    call: Call,
                    e: IOException,
                ) {
                    continuation.resumeWithException(exception = e)
                }

                override fun onResponse(
                    call: Call,
                    response: Response,
                ) {
                    if (!continuation.isActive) {
                        response.close()
                        return
                    }
                    val value = try {
                        response.use { readResponse(it) }
                    } catch (error: Throwable) {
                        // Deliver callback failures to the caller without turning cancellation or fatal errors into Result.
                        continuation.resumeWithException(exception = error)
                        return
                    }
                    continuation.resume(value = value)
                }
            },
        )
    }

    private fun source(file: SharedFile): InputStream =
        file.text?.let { ByteArrayInputStream(it.toByteArray(Charsets.UTF_8)) }
            ?: file.uri?.let { context.contentResolver.openInputStream(Uri.parse(it)) }
            ?: error("无法打开文件 ${file.name}")

    fun respond(
        requestId: String,
        accept: Boolean,
    ) {
        if (sessions[requestId]?.answer?.complete(accept) == true) {
            mutableState.update { it.copy(incoming = it.incoming?.takeUnless { request -> request.id == requestId }) }
        }
    }

    fun cancel(transferId: String) {
        val id = transferId.substringBefore(':')
        outgoing[id]?.let { batch ->
            batch.cancelled.set(true)
            batch.calls.forEach { it.cancel() }
            applicationScope.launch(Dispatchers.IO) { cancelRemote(batch = batch) }
        }
        sessions[id]?.let { cancelReceive(session = it) }
    }

    private suspend fun cancelRemote(batch: OutgoingSession) {
        val remoteId = batch.remoteId ?: return
        // Remote cleanup is best effort in the application scope after local cancellation or a failed upload.
        catchingResult(
            mapError = { error -> error },
        ) {
            awaitResponse(
                call = client(peer = batch.peer)
                    .newCall(
                        Request
                            .Builder()
                            .url(
                                url =
                                url(
                                    peer = batch.peer,
                                    route = "cancel",
                                ).newBuilder()
                                    .addQueryParameter(
                                        "sessionId",
                                        remoteId,
                                    ).build(),
                            ).post(ByteArray(0).toRequestBody())
                            .build(),
                    ),
                readResponse = { Unit },
            )
        }
    }

    private fun cancelReceive(session: ReceiveSession) {
        session.cancelled.set(true)
        session.answer.complete(false)
        session.activeStreams.forEach { stream ->
            catchingResult(
                mapError = { error -> error },
            ) { stream.close() }
        }
        sessions.remove(session.id)
        mutableState.update { current ->
            current.copy(
                incoming = current.incoming?.takeUnless { it.id == session.id },
                transfers =
                current.transfers.map {
                    if (it.id.startsWith("${session.id}:") &&
                        it.status.isActive()
                    ) {
                        it.copy(status = TransferStatus.Cancelled)
                    } else {
                        it
                    }
                },
            )
        }
    }

    private fun ownInfo(): JSONObject =
        JSONObject()
            .put(
                "alias",
                settings.alias,
            ).put(
                "version",
                "2.2",
            ).put(
                "deviceModel",
                Build.MODEL,
            ).put(
                "deviceType",
                "mobile",
            ).put(
                "fingerprint",
                localIdentity().fingerprint,
            ).put(
                "port",
                settings.port,
            ).put(
                "protocol",
                "https",
            ).put(
                "download",
                false,
            )

    private fun parsePeer(
        json: JSONObject,
        ip: String,
        defaultPort: Int = DISCOVERY_PORT,
        defaultProtocol: String = "https",
    ): Peer {
        val protocol =
            json.optString(
                "protocol",
                defaultProtocol,
            )
        require(protocol == "https" || protocol == "http") { "不支持的传输协议" }
        val port =
            json.optInt(
                "port",
                defaultPort,
            )
        require(port in 1..65535) { "端口无效" }
        return Peer(
            fingerprint = json.optString("fingerprint").take(256),
            alias =
            json
                .optString(
                    "alias",
                    ip,
                ).take(120),
            ip = ip,
            port = port,
            protocol = protocol,
            deviceModel = json.optString("deviceModel").take(120),
            deviceType =
            json
                .optString(
                    "deviceType",
                    "mobile",
                ).take(32),
        )
    }

    private fun client(
        peer: Peer,
        discovery: Boolean = false,
    ): OkHttpClient {
        val deviceIdentity = localIdentity()
        val expected = if (discovery) "" else normalizedFingerprint(value = peer.fingerprint)
        return clients.getOrPut("${peer.protocol}:${peer.ip}:${peer.port}:$expected") {
            val trust =
                object : X509TrustManager {
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

                    override fun checkClientTrusted(
                        chain: Array<out X509Certificate>?,
                        authType: String?,
                    ) = Unit

                    override fun checkServerTrusted(
                        chain: Array<out X509Certificate>?,
                        authType: String?,
                    ) {
                        if (chain.isNullOrEmpty()) throw java.security.cert.CertificateException("设备没有提供证书")
                        if (expected.isNotBlank() && certificateFingerprint(certificate = chain.first()) != expected) {
                            throw java.security.cert.CertificateException("设备证书与发现时不一致，请重新发现设备")
                        }
                    }
                }
            val tls =
                SSLContext.getInstance("TLS").apply {
                    init(
                        deviceIdentity.keyManagers,
                        arrayOf(trust),
                        SecureRandom(),
                    )
                }
            OkHttpClient
                .Builder()
                .sslSocketFactory(
                    tls.socketFactory,
                    trust,
                ).hostnameVerifier { _, _ -> true }
                .connectTimeout(
                    5,
                    TimeUnit.SECONDS,
                ).readTimeout(
                    90,
                    TimeUnit.SECONDS,
                ).writeTimeout(
                    90,
                    TimeUnit.SECONDS,
                ).followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .build()
        }
    }

    private fun url(
        peer: Peer,
        route: String,
    ) = okhttp3.HttpUrl
        .Builder()
        .scheme(peer.protocol)
        .host(peer.ip)
        .port(peer.port)
        .addPathSegments("api/localsend/v2/$route")
        .build()

    private fun addRecord(record: TransferRecord) {
        mutableState.update { it.copy(transfers = (listOf(record) + it.transfers).take(500)) }
    }

    private fun updateRecord(
        id: String,
        block: (TransferRecord) -> TransferRecord,
    ) {
        mutableState.update {
            it.copy(
                transfers =
                it.transfers.map { record ->
                    if (record.id ==
                        id
                    ) {
                        block(record)
                    } else {
                        record
                    }
                },
            )
        }
    }

    private fun checkCancelled(batch: OutgoingSession) {
        if (batch.cancelled.get()) throw IOException("传输已取消")
    }

    private inner class ProtocolServer(
        port: Int,
    ) : NanoHTTPD(port) {
        override fun serve(http: IHTTPSession): Response {
            return try {
                val route = http.uri.removePrefix("/api/localsend/v2/")
                when {
                    http.method == Method.GET && route == "info" ->
                        json(
                            code = 200,
                            body = ownInfo(),
                        )
                    http.method == Method.POST && route == "register" -> {
                        val info = readJson(http = http)
                        remember(
                            peer =
                            parsePeer(
                                json = info,
                                ip = http.remoteIpAddress,
                            ),
                        )
                        json(
                            code = 200,
                            body = ownInfo(),
                        )
                    }
                    http.method == Method.POST && route == "prepare-upload" -> prepare(http = http)
                    http.method == Method.POST && route == "upload" -> upload(http = http)
                    http.method == Method.POST && route == "cancel" -> {
                        val id =
                            parameter(
                                http = http,
                                key = "sessionId",
                            )
                        val session =
                            sessions[id] ?: return json(
                                code = 403,
                                message = "无效会话",
                            )
                        if (session.peer.ip != http.remoteIpAddress) {
                            return json(
                                code = 403,
                                message = "无效来源",
                            )
                        }
                        cancelReceive(session = session)
                        json(code = 200)
                    }
                    else ->
                        json(
                            code = 404,
                            message = "接口不存在",
                        )
                }
            } catch (error: IllegalArgumentException) {
                json(
                    code = 400,
                    message = error.message ?: "无效请求",
                )
            } catch (error: org.json.JSONException) {
                json(
                    code = 400,
                    message = "无效 JSON",
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                json(
                    code = 500,
                    message = error.message ?: "传输失败",
                )
            }
        }

        private fun prepare(http: IHTTPSession): Response {
            if (!settings.isReceiveEnabled) {
                return json(
                    code = 403,
                    message = "已暂停接收",
                )
            }
            val metadata = readJson(http = http)
            val info = metadata.getJSONObject("info")
            val peer =
                parsePeer(
                    json = info,
                    ip = http.remoteIpAddress,
                )
            val rawFiles = metadata.getJSONObject("files")
            require(rawFiles.length() in 1..500) { "文件数量必须为 1 至 500" }
            val files = LinkedHashMap<String, SharedFile>()
            val checksums = HashMap<String, String>()
            for (key in rawFiles.keys()) {
                require(key.isNotBlank() && key.length <= 256) { "文件标识无效" }
                val raw = rawFiles.getJSONObject(key)
                val size = raw.getLong("size")
                require(size >= 0) { "文件大小无效" }
                val name = raw.getString("fileName")
                require(name.isNotBlank() && name.length <= 4096) { "文件名无效" }
                val mime =
                    raw
                        .optString(
                            "fileType",
                            "application/octet-stream",
                        ).take(200)
                files[key] =
                    SharedFile(
                        id = key,
                        name = safeFileName(name = name),
                        size = size,
                        mimeType = mime,
                    )
                if (!raw.isNull("sha256") && raw.has("sha256")) {
                    val checksum = normalizedFingerprint(value = raw.getString("sha256"))
                    require(checksum.matches(Regex("[0-9a-f]{64}"))) { "校验值无效" }
                    checksums[key] = checksum
                }
            }
            val id = UUID.randomUUID().toString()
            val session =
                ReceiveSession(
                    id = id,
                    peer = peer,
                    files = files,
                    checksums = checksums,
                    tokens =
                    files.keys.associateWith {
                        UUID.randomUUID().toString()
                    },
                )
            synchronized(receiveLock) {
                if (!settings.isReceiveEnabled) {
                    return json(
                        code = 403,
                        message = "已暂停接收",
                    )
                }
                if (sessions.isNotEmpty()) {
                    return json(
                        code = 409,
                        message = "正在处理其他传输",
                    )
                }
                sessions[id] = session
                if (settings.shouldSaveAutomatically) {
                    session.answer.complete(true)
                } else {
                    mutableState.update {
                        it.copy(
                            incoming =
                            IncomingRequest(
                                id = id,
                                peer = peer,
                                files = files.values.toList(),
                            ),
                        )
                    }
                }
            }
            remember(peer = peer)
            val accepted = runBlocking { withTimeoutOrNull(60_000) { session.answer.await() } } == true
            mutableState.update { it.copy(incoming = it.incoming?.takeUnless { request -> request.id == id }) }
            if (!accepted || session.cancelled.get() || !settings.isReceiveEnabled) {
                sessions.remove(id)
                return json(
                    code = 403,
                    message = "接收方拒绝或请求已超时",
                )
            }
            files.values.forEach { file ->
                addRecord(
                    record =
                    TransferRecord(
                        id = "$id:${file.id}",
                        fileName = file.name,
                        peerName = peer.alias,
                        direction = Direction.Receive,
                        totalBytes = file.size,
                        mimeType = file.mimeType,
                    ),
                )
            }
            val tokens = JSONObject()
            session.tokens.forEach { (key, value) ->
                tokens.put(
                    key,
                    value,
                )
            }
            return json(
                code = 200,
                body =
                JSONObject()
                    .put(
                        "sessionId",
                        id,
                    ).put(
                        "files",
                        tokens,
                    ),
            )
        }

        private fun upload(http: IHTTPSession): Response {
            val id =
                parameter(
                    http = http,
                    key = "sessionId",
                )
            val fileId =
                parameter(
                    http = http,
                    key = "fileId",
                )
            val token =
                parameter(
                    http = http,
                    key = "token",
                )
            val session =
                sessions[id] ?: return json(
                    code = 403,
                    message = "无效会话",
                )
            if (session.cancelled.get() || !session.answer.isCompleted || session.peer.ip != http.remoteIpAddress ||
                session.tokens[fileId] != token
            ) {
                return json(
                    code = 403,
                    message = "来源或令牌无效",
                )
            }
            val file =
                session.files[fileId] ?: return json(
                    code = 400,
                    message = "文件不存在",
                )
            if (session.completed.contains(fileId) || !session.uploading.add(fileId)) {
                return json(
                    code = 409,
                    message = "文件正在上传或已经完成",
                )
            }
            val recordId = "$id:$fileId"
            val lengthHeader = http.headers["content-length"]
            val length = lengthHeader?.toLongOrNull()
            val encoding = http.headers["transfer-encoding"]
            val chunked =
                encoding.equals(
                    "chunked",
                    ignoreCase = true,
                ) && lengthHeader == null
            if (!chunked && (length != file.size || encoding != null)) {
                session.uploading.remove(fileId)
                updateRecord(id = recordId) {
                    it.copy(
                        status = TransferStatus.Failed,
                        error = "文件大小与声明不符",
                    )
                }
                session.completed.add(fileId)
                finishSessionIfComplete(session = session)
                return json(
                    code = 400,
                    message = "文件大小与声明不符",
                )
            }
            var destination: ReceiveStorage.Destination? = null
            return try {
                val input =
                    if (chunked) {
                        ChunkedBodyInputStream(
                            source = http.inputStream,
                            limit = file.size,
                        )
                    } else {
                        http.inputStream
                    }
                val target =
                    receiveStorage.create(
                        name = file.name,
                        mime = file.mimeType,
                        treeUri = settings.saveTreeUri,
                    )
                destination = target
                session.activeStreams.add(http.inputStream)
                if (session.cancelled.get()) throw IOException("传输已取消")
                updateRecord(id = recordId) { it.copy(status = TransferStatus.Transferring) }
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
                var lastUpdate = 0L
                target.stream.use { output ->
                    val buffer = ByteArray(65_536)
                    while (received < file.size) {
                        if (session.cancelled.get()) throw IOException("传输已取消")
                        val count =
                            input.read(
                                buffer,
                                0,
                                minOf(
                                    buffer.size.toLong(),
                                    file.size - received,
                                ).toInt(),
                            )
                        if (count < 0) throw BodyFormatException(message = "文件内容不完整")
                        if (count == 0) continue
                        output.write(
                            buffer,
                            0,
                            count,
                        )
                        digest.update(
                            buffer,
                            0,
                            count,
                        )
                        received += count
                        session.touchedAt = System.currentTimeMillis()
                        if (session.touchedAt - lastUpdate > 100 || received == file.size) {
                            updateRecord(id = recordId) { it.copy(transferredBytes = received) }
                            lastUpdate = session.touchedAt
                        }
                    }
                    if (chunked && input.read() != -1) throw BodyFormatException(message = "文件大小与声明不符")
                    output.flush()
                }
                if (session.cancelled.get()) throw IOException("传输已取消")
                val expected = session.checksums[fileId]
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (expected != null && actual != expected) {
                    target.delete()
                    updateRecord(id = recordId) {
                        it.copy(
                            status = TransferStatus.Failed,
                            error = "SHA-256 校验失败",
                        )
                    }
                    json(
                        code = 422,
                        message = "SHA-256 校验失败",
                    )
                } else {
                    target.commit()
                    val completed =
                        TransferRecord(
                            id = recordId,
                            fileName = file.name,
                            peerName = session.peer.alias,
                            direction = Direction.Receive,
                            totalBytes = file.size,
                            transferredBytes = file.size,
                            status = TransferStatus.Completed,
                            createdAt =
                            mutableState.value.transfers
                                .firstOrNull { it.id == recordId }
                                ?.createdAt ?: System.currentTimeMillis(),
                            uri = target.uri.toString(),
                            mimeType = file.mimeType,
                        )
                    updateRecord(id = recordId) { completed }
                    // This one-shot queue is intentionally independent of replayed transfer state.
                    receivedFileEvents.trySend(completed)
                    json(code = 200)
                }
            } catch (error: Exception) {
                catchingResult(
                    mapError = { cleanupError -> cleanupError },
                ) { destination?.stream?.close() }
                catchingResult(
                    mapError = { cleanupError -> cleanupError },
                ) { destination?.delete?.invoke() }
                if (error is CancellationException) throw error
                updateRecord(id = recordId) {
                    it.copy(
                        status = if (session.cancelled.get()) TransferStatus.Cancelled else TransferStatus.Failed,
                        error = error.message,
                    )
                }
                json(
                    code =
                    if (session.cancelled.get()) {
                        403
                    } else if (error is BodyFormatException) {
                        400
                    } else {
                        500
                    },
                    message =
                    error.message ?: "无法接收文件",
                )
            } finally {
                session.activeStreams.remove(http.inputStream)
                session.uploading.remove(fileId)
                session.completed.add(fileId)
                finishSessionIfComplete(session = session)
            }
        }

        private fun readJson(http: IHTTPSession): JSONObject {
            val encoding = http.headers["transfer-encoding"]
            val lengthHeader = http.headers["content-length"]
            if (
                encoding.equals(
                    "chunked",
                    ignoreCase = true,
                ) && lengthHeader == null
            ) {
                val input =
                    ChunkedBodyInputStream(
                        source = http.inputStream,
                        limit = 1_048_576,
                    )
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                try {
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(
                            buffer,
                            0,
                            count,
                        )
                    }
                } catch (error: BodyFormatException) {
                    throw IllegalArgumentException(
                        error.message,
                        error,
                    )
                }
                return JSONObject(output.toString("UTF-8"))
            }
            val length = lengthHeader?.toLongOrNull() ?: throw IllegalArgumentException("缺少请求长度")
            require(length in 1..1_048_576 && encoding == null) { "请求过大或格式无效" }
            val data = ByteArray(length.toInt())
            var read = 0
            while (read < data.size) {
                val count =
                    http.inputStream.read(
                        data,
                        read,
                        data.size - read,
                    )
                require(count > 0) { "请求内容不完整" }
                read += count
            }
            return JSONObject(
                String(
                    data,
                    Charsets.UTF_8,
                ),
            )
        }

        private fun parameter(
            http: IHTTPSession,
            key: String,
        ): String =
            http.parameters[key]
                ?.firstOrNull()
                ?.takeIf { it.isNotBlank() } ?: throw IllegalArgumentException("缺少参数 $key")

        private fun json(
            code: Int,
            message: String,
        ): Response =
            json(
                code = code,
                body =
                JSONObject().put(
                    "message",
                    message,
                ),
            )

        private fun json(
            code: Int,
            body: JSONObject = JSONObject(),
        ): Response =
            newFixedLengthResponse(
                object : Response.IStatus {
                    override fun getRequestStatus() = code

                    override fun getDescription() =
                        "$code ${when (code) {
                            200 -> "OK"
                            400 -> "Bad Request"
                            403 -> "Forbidden"
                            404 -> "Not Found"
                            409 -> "Conflict"
                            422 -> "Unprocessable Entity"
                            else -> "Internal Server Error"
                        }}"
                },
                "application/json; charset=utf-8",
                if (code >= 400) "" else body.toString(),
            ).apply { closeConnection(true) }
    }

    private fun finishSessionIfComplete(session: ReceiveSession) {
        if (session.completed.size == session.files.size) sessions.remove(session.id)
    }

    private fun localAddress(): String {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active =
            connectivityManager
                ?.getLinkProperties(connectivityManager.activeNetwork)
                ?.linkAddresses
                ?.map { it.address }
                ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
        return active?.hostAddress ?: networkInterfaces()
            .flatMap { Collections.list(it.inetAddresses) }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
            .orEmpty()
    }

    private fun networkInterfaces(): List<NetworkInterface> =
        catchingResult(
            mapError = { error -> error },
        ) {
            Collections.list(NetworkInterface.getNetworkInterfaces()).filter {
                it.isUp && !it.isLoopback &&
                    it.supportsMulticast()
            }
        }.getOrElse { emptyList() }

    private class TransferException(
        message: String,
        val status: TransferStatus,
    ) : IOException(message)

    companion object {
        private const val GROUP = "224.0.0.167"
        private const val DISCOVERY_PORT = 53317
        private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}

private fun TransferStatus.isActive() = this == TransferStatus.Waiting || this == TransferStatus.Transferring
