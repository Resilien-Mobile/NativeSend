package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.peer.model.Peer
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred

/**
 * 保存接收批次的审批、文件凭据和活动流，供接收流程检查与取消。
 *
 * @property sessionId 本机为本次接收分配的 UUID，返回发送方并用作记录 ID 前缀。
 * @property sendingPeer 协商时记录的发送设备，真实来源 IP 用于授权上传和远端取消。
 * @property sharedFiles 以文件 ID 索引的已校验接收清单，保留发送清单顺序。
 * @property expectedChecksums 仅包含对端提供摘要的文件 ID 到规范化 SHA-256 映射，缺项表示不校验摘要。
 * @property acceptedFileTokens 每个允许上传文件的独立随机令牌，必须与请求中的文件 ID 一起校验。
 */
internal class IncomingTransferSession(
    val sessionId: String,
    val sendingPeer: Peer,
    val sharedFiles: Map<String, SharedFile>,
    val expectedChecksums: Map<String, String>,
    val acceptedFileTokens: Map<String, String>,
) {

    // 一次性审批与批次取消
    val approvalDecision = CompletableDeferred<Boolean>()
    val isCancelled = AtomicBoolean(false)
    // 单文件并发占用与完成消重
    val uploadingFileIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    val completedFileIds: MutableSet<String> = ConcurrentHashMap.newKeySet()
    // 活动正文资源与会话保鲜
    val activeInputStreams: MutableSet<InputStream> = ConcurrentHashMap.newKeySet()
    @Volatile var lastActivityTimeMillis: Long = System.currentTimeMillis()

}
