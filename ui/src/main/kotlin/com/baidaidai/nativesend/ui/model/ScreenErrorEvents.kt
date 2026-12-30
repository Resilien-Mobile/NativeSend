package com.baidaidai.nativesend.ui.model

import com.baidaidai.nativesend.domain.error.NativeSendError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * 在调用方的页面协程作用域发送领域错误；传入 null 表示用户已经确认并清除错误。
 * 错误仍由各 ViewModel 自己持有的 SharedFlow 发布，根布局统一负责展示。
 *
 * @receiver 当前 ViewModel 的页面协程作用域，错误发布任务随该作用域的生命周期结束。
 * @param screenErrorEvents 当前页面自有的错误事件流，根布局主动收集该流以显示或清除确认弹窗。
 * @param screenError 要展示的领域错误；用户确认后传 null 清除当前错误。
 */
fun CoroutineScope.publishScreenError(
    screenErrorEvents: MutableSharedFlow<NativeSendError?>,
    screenError: NativeSendError?,
) {

    launch {

        screenErrorEvents.emit(value = screenError)

    }

}
