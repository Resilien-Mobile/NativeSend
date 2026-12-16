package com.baidaidai.nativesend.data.runtime.gateway

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.github.michaelbull.result.Result
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ForegroundServiceGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : ForegroundServiceGateway {
    override fun hasNetworkPermission(): Boolean =
        Build.VERSION.SDK_INT < 37 ||
            ContextCompat.checkSelfPermission(
                context,
                "android.permission.ACCESS_LOCAL_NETWORK",
            ) == PackageManager.PERMISSION_GRANTED

    override fun startForegroundService(): Result<Unit, RuntimeError> = catchingResult(
        mapError = { error ->
            RuntimeError(
                message = error.localizedMessage ?: "前台服务启动失败，请重新开启服务",
                cause = error,
            )
        },
    ) {
        ContextCompat.startForegroundService(
            context,
            serviceIntent(),
        )
    }

    override fun stopForegroundService(): Result<Unit, RuntimeError> = catchingResult(
        mapError = { error ->
            RuntimeError(
                message = error.localizedMessage ?: "前台服务停止失败，请重试",
                cause = error,
            )
        },
    ) {
        context.stopService(serviceIntent())
    }

    private fun serviceIntent(): Intent =
        Intent().setClassName(
            context.packageName,
            "com.baidaidai.nativesend.service.receiver.TransferService",
        )
}
