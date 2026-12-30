package com.baidaidai.nativesend.data.transfer.network

/**
 * 表示接收方的协商结果，204 响应使用 [isAlreadyCompleted] 跳过文件上传。
 *
 * @property acceptedFileTokens 接收方接受文件的 ID 到临时上传令牌映射，原始清单中缺少令牌的项视为拒绝。
 * @property isAlreadyCompleted true 对应 204，表示对端无需后续上传，发送器直接完成所有文件记录。
 */
internal data class OutgoingTransferPreparation(
    val acceptedFileTokens: Map<String, String> = emptyMap(),
    val isAlreadyCompleted: Boolean = false,
)
