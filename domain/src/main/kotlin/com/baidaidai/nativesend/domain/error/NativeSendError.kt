package com.baidaidai.nativesend.domain.error

/** 统一的用户可呈现领域错误，保留标题、说明和平台原始原因。 */
interface NativeSendError {

    // 用户交互文案
    /** 强制确认弹窗展示的领域操作标题。 */
    val title: String

    /** 向用户说明失败原因及可行操作的正文。 */
    val message: String

    // 原始失败诊断
    /** 平台或底层失败的原始原因；纯业务校验失败可以没有异常。 */
    val cause: Throwable?

}
