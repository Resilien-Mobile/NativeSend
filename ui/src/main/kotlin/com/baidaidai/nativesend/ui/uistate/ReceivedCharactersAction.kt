package com.baidaidai.nativesend.ui.uistate

/**
 * 将一次明确的文本操作及完整正文交给根布局，不携带本机文件 URI。
 *
 * @property actionType 用户选择复制或打开链接的系统操作。
 * @property characters 用户当次点击所对应的完整正文；复制保留原文，打开时重新校验 URI。
 */
data class ReceivedCharactersAction(
    val actionType: ReceivedCharactersActionType,
    val characters: String,
)
