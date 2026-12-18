package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.transfer.model.SharedFile

/**
 * 将已通过来源、凭据和重复上传检查的请求交给文件写入器。
 *
 * @property receivingSession 已批准且未取消的接收会话，提供可选摘要、活动流登记和取消状态。
 * @property sharedFile 已通过清单、令牌和重复上传校验的唯一文件，大小用于验证实际正文。
 * @property httpRequest 当前文件的流式 HTTP 请求，正文流由服务端请求作用域最终关闭。
 * @property transferRecordId 由会话 ID 与文件 ID 组成的记录键，写入器用它更新进度和保留创建时间。
 */
internal data class IncomingFileUpload(
    val receivingSession: IncomingTransferSession,
    val sharedFile: SharedFile,
    val httpRequest: LocalSendHttpRequest,
    val transferRecordId: String,
)
