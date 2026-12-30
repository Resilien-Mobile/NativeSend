package com.baidaidai.nativesend.domain.transfer.model

import com.baidaidai.nativesend.domain.peer.model.Peer

/**
 * 接收服务、附近设备、待审批会话与文件传输记录的实时快照。
 *
 * @property isRunning 本机接收监听器是否已经成功启动，不表示当前有文件正在传输。
 * @property localIp 当前可用于局域网通信的本机地址。
 * @property fingerprint 本机在 HTTP 公告中使用的随机设备标识，用于排除自身。
 * @property peers 当前仍可发现的附近设备。
 * @property incoming 等待用户确认的接收请求，直接接收时可以为空。
 * @property transfers 按单个文件保存的发送、接收进度与终止结果。
 */
data class TransferState(
    val isRunning: Boolean = false,
    val localIp: String = "",
    val fingerprint: String = "",
    val peers: List<Peer> = emptyList(),
    val incoming: IncomingRequest? = null,
    val transfers: List<TransferRecord> = emptyList(),
)
