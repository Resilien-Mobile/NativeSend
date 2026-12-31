package com.baidaidai.nativesend.domain.diagnostic.model

/** 诊断事件按调试细节、正常行为、可恢复异常和操作失败区分。 */
enum class DiagnosticLogLevel {

    Debug,
    Info,
    Warning,
    Error,

}
