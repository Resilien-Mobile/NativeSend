package com.baidaidai.nativesend

import android.app.Application
import com.baidaidai.nativesend.application.runtime.InitializeNativeSendUseCase
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class NativeSendApplication : Application() {
    @Inject lateinit var initializeNativeSend: InitializeNativeSendUseCase

    override fun onCreate() {
        super.onCreate()
        initializeNativeSend()
    }
}
