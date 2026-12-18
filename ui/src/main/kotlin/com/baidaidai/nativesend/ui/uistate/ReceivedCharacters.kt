package com.baidaidai.nativesend.ui.uistate

/**
 * 已保存并完整读取的前台接收文本，独立于只持有交互标志的页面状态。
 *
 * @property transferRecordId 对应已完成的接收记录，用于关闭和操作时避免作用到下一条内容。
 * @property fileName 保存后的文件名称，用于弹窗标题和剪贴板标签。
 * @property peerName 发送设备的显示名称，用于说明内容来源。
 * @property characters 未截断且保留原始空白的完整 UTF-8 文本。
 */
data class ReceivedCharacters(
    val transferRecordId: String,
    val fileName: String,
    val peerName: String,
    val characters: String,
)
