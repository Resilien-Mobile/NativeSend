package com.baidaidai.nativesend.domain.transfer.model

import com.baidaidai.nativesend.domain.peer.model.DevicePlatform

/**
 * 单个文件的传输进度、终止状态以及保存后的内容位置。
 *
 * @property id 本机单文件记录标识，用于更新进度和定位所属传输会话。
 * @property fileName 本次发送或接收的文件名，用于进度展示和完成通知。
 * @property peerName 与本次文件传输有关的另一台设备名称。
 * @property direction 相对于本机的发送或接收方向。
 * @property totalBytes 该文件声明并用于校验的完整字节长度。
 * @property transferredBytes 已经完成读写的字节数，供实时进度及持续通知使用。
 * @property status 文件当前处于等待、传输、完成、拒绝、取消或失败中的哪一个阶段。
 * @property createdAt 记录创建时的 Unix 毫秒时间；接收保存完成后保留原值。
 * @property mimeType 文件内容类型，用于打开已保存文件、完成通知分类及前台文本读取。
 * @property uri 可供本机打开的内容位置，尚未保存时可以为空。
 * @property error 该文件的结果说明；需要用户确认的完整领域错误通过独立事件流发送。
 * @property peerDevicePlatform 创建记录时识别的对端平台，接收完成通知保留此值而不依赖设备继续在线。
 * @property peerDeviceType 对端公告的手机、电脑等形态，平台未知时用于通知图标兜底。
 */
data class TransferRecord(
    val id: String,
    val fileName: String,
    val peerName: String,
    val direction: Direction,
    val totalBytes: Long,
    val transferredBytes: Long = 0,
    val status: TransferStatus = TransferStatus.Waiting,
    val createdAt: Long = System.currentTimeMillis(),
    val uri: String? = null,
    val mimeType: String = "application/octet-stream",
    val error: String? = null,
    val peerDevicePlatform: DevicePlatform = DevicePlatform.Unknown,
    val peerDeviceType: String = "",
) {

    /** 本机收发批次标识，同批文件共享此值，供进度汇总和整批取消使用。 */
    val sessionId: String = id.substringBefore(delimiter = ':')

    /** 返回界面展示的完成比例；零字节文件完成后显示为 100%。 */
    val progress: Float
        get() =
            when {

                totalBytes > 0 ->
                    (transferredBytes.toFloat() / totalBytes).coerceIn(
                        minimumValue = 0f,
                        maximumValue = 1f,
                    )
                status == TransferStatus.Completed -> 1f
                else -> 0f

            }

}
