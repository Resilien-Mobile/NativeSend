package com.baidaidai.nativesend

import android.app.Application
import com.baidaidai.nativesend.application.runtime.InitializeNativeSendUseCase
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/** 建立应用级依赖容器并初始化唯一的传输运行协调器。 */
@HiltAndroidApp
class NativeSendApplication : Application() {

    // 进程级运行策略初始化
    @Inject lateinit var initializeNativeSendUseCase: InitializeNativeSendUseCase

    /** 注册进程级监听策略和错误转发订阅。 */
    override fun onCreate() {

        super.onCreate()
        initializeNativeSendUseCase()

    }

}
