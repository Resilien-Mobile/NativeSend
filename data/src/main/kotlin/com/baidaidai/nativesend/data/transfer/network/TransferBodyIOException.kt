package com.baidaidai.nativesend.data.transfer.network

import com.baidaidai.nativesend.domain.transfer.error.TransferError
import java.io.IOException

/**
 * 将领域失败适配为请求体的 I/O 中断信号，发送流程仍返回原始领域对象。
 *
 * @property transferError 文件源打开、读取或上传复制失败的原始领域错误，发送器会从此 I/O 适配中还原，避免丢失原因。
 */
internal class TransferBodyIOException(
    val transferError: TransferError,
) : IOException(transferError.message, transferError.cause)
