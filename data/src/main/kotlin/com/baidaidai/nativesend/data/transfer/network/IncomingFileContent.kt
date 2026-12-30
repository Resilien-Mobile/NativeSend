package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import java.io.InputStream

/**
 * 将 HTTP 上传或已验证完整的内联文字统一交给文件提交管线，不持有 HTTP 协议状态。
 *
 * @property receivingSession 已接受的接收会话，提供取消标记、摘要和活动输入流登记。
 * @property sharedFile 正文对应的文件元数据，size 必须与最终写入字节数一致。
 * @property inputStream 已授权的完整内容流；HTTP 流由请求适配器关闭，文字使用无需外部资源的内存流。
 * @property transferRecordId 会话 ID 与文件 ID 组成的稳定记录标识，用于进度及完成记录。
 * @property shouldCheckEndOfStream 是否在声明大小之后检查 EOF；分块上传和内联文字需要此检查。
 */
internal data class IncomingFileContent(
    val receivingSession: IncomingTransferSession,
    val sharedFile: SharedFile,
    val inputStream: InputStream,
    val transferRecordId: String,
    val shouldCheckEndOfStream: Boolean,
)
