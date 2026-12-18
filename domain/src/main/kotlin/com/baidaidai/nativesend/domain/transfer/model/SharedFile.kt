package com.baidaidai.nativesend.domain.transfer.model

import java.util.UUID

/**
 * 待发送或待接收文件的内容引用与元数据；文字以 UTF-8 字节传输。
 *
 * @property id 文件在传输协商和令牌映射中的标识。
 * @property name 展示给用户并作为接收文件名使用的名称，接收保存时仍须进行路径安全处理。
 * @property mimeType 文件或文字的内容类型，用于接收分类、通知及打开文件；未知类型使用二进制通用类型。
 * @property size 已解析的字节长度；发送前需要取得可靠的实际长度。
 * @property uri 本机读取文件内容的位置，接收协商中的远端文件可以不提供。
 * @property text 内存中的完整文字内容，与仅用于协商的预览文本不同。
 */
data class SharedFile(
    val id: String = UUID
        .randomUUID()
        .toString(),
    val name: String,
    val size: Long,
    val mimeType: String = "application/octet-stream",
    val uri: String? = null,
    val text: String? = null,
)
