package com.baidaidai.nativesend.ui.model

import androidx.lifecycle.ViewModel
import com.baidaidai.nativesend.application.diagnostic.ClearDiagnosticLogUseCase
import com.baidaidai.nativesend.application.diagnostic.ObserveDiagnosticLogUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * 向日志页提供当前进程的只读记录，搜索、筛选和暂停查看仅在页面内生效。
 *
 * @param observeDiagnosticLogUseCase 订阅诊断记录，不重复采集网络事件。
 * @property clearDiagnosticLogUseCase 清空所有级别的历史。
 */
@HiltViewModel
class DiagnosticLogViewModel @Inject constructor(
    observeDiagnosticLogUseCase: ObserveDiagnosticLogUseCase,
    private val clearDiagnosticLogUseCase: ClearDiagnosticLogUseCase,
) : ViewModel() {

    val entries = observeDiagnosticLogUseCase()

    /** 仅由清空确认按钮触发，包含被筛选条件隐藏的记录。 */
    fun clearLog() = clearDiagnosticLogUseCase()

}
