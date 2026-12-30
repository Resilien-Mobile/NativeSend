package com.baidaidai.nativesend.domain.file.model

/** 前台文本弹窗与剪贴板只读取不超过 256 KiB 的完整 UTF-8 正文，超限时保留原文件并报告错误。 */
const val MAX_RECEIVED_CHARACTERS_BYTES = 256 * 1024
