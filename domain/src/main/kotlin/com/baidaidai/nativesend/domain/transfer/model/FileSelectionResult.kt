package com.baidaidai.nativesend.domain.transfer.model

import com.baidaidai.nativesend.domain.file.error.FileError

/**
 * 批量共享内容解析结果，同时保留可用文件与各项领域错误。
 *
 * @property files 成功读取并准备好的共享项；单项失败不会移除其余可用项。
 * @property errors 输入内容逐项解析失败的说明，供调用方将错误发往独立弹窗事件通道。
 */
data class FileSelectionResult(
    val files: List<SharedFile>,
    val errors: List<FileError> = emptyList(),
)
