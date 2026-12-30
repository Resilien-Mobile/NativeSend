package com.baidaidai.nativesend.domain.transfer.model

import com.baidaidai.nativesend.domain.peer.model.Peer

/**
 * 等待本机用户确认的接收会话及其文件清单。
 *
 * @property id 待审批接收会话的本机标识，确认或拒绝时须传回同一个标识。
 * @property peer 请求向本机发送内容的设备，用于展示来源并验证后续上传身份。
 * @property files 发送方协商的共享项清单，包含名称、类型及声明的字节长度。
 */
data class IncomingRequest(
    val id: String,
    val peer: Peer,
    val files: List<SharedFile>,
)
