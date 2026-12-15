package com.baidaidai.nativesend.data.runtime.gateway

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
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

    override fun startForegroundService() {
        ContextCompat.startForegroundService(
            context,
            serviceIntent(),
        )
    }

    override fun stopForegroundService() {
        context.stopService(serviceIntent())
    }

    private fun serviceIntent(): Intent =
        Intent().setClassName(
            context.packageName,
            "com.baidaidai.nativesend.service.receiver.TransferService",
        )
}
