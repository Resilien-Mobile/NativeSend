package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.peer.model.Peer
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Job

/**
 * 保存一个发送批次的目标、取消标志和请求资源，不处理网络或界面状态。
 *
 * @property localSessionId 本机发送批次 UUID，用于注册可取消会话及构造逐文件记录 ID。
 * @property httpRoute 建立会话时固定的 HTTP 路由，取消和上传都沿用该选择。
 * @property targetPeer HTTP 接收设备，批次中所有协商、上传和远端撤销都使用该地址和端口。
 */
internal class OutgoingTransferSession(
    val localSessionId: String,
    val targetPeer: Peer,
    val httpRoute: LocalSendHttpRoute,
) {

    // 批次取消与远端结束标记
    val isCancelled = AtomicBoolean(false)
    val isRemoteCancellationRequested = AtomicBoolean(false)
    /** 所有被接受的文件已完成上传或协商已直接结束，此后部分拒绝结果不应触发远端取消。 */
    val hasFinishedUploadingAcceptedFiles = AtomicBoolean(false)

    // 每批仅有一个串行请求，取消入口可跨线程读取当前请求。
    @Volatile var activeRequestJob: Job? = null
    @Volatile var remoteSessionId: String? = null

}
