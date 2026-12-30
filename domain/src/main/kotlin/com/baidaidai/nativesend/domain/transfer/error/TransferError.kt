package com.baidaidai.nativesend.domain.transfer.error

import com.baidaidai.nativesend.domain.error.NativeSendError

/**
 * 局域网发现、传输协商或文件收发失败。
 *
 * @property message 可直接向用户解释失败原因的说明，必要时包含平台错误详情。
 * @property cause 导致失败的原始平台或底层异常；业务校验失败时可为空。
 * @property title 强制确认错误弹窗所展示的标题，默认使用所属领域的操作名称。
 */
data class TransferError(
    override val message: String,
    override val cause: Throwable? = null,
    override val title: String = "传输失败",
) : NativeSendError
