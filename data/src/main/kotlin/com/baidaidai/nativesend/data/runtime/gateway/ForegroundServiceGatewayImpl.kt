package com.baidaidai.nativesend.data.runtime.gateway

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.baidaidai.nativesend.core.result.catchingResult
import com.baidaidai.nativesend.data.diagnostic.repository.InMemoryDiagnosticLogRepository
import com.baidaidai.nativesend.domain.diagnostic.model.DiagnosticLogLevel
import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import com.github.michaelbull.result.Result
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 适配 Android 本地网络权限和持续接收前台服务的启动、停止入口。
 *
 * @property diagnosticLogRepository 记录缺少局域网权限和前台服务请求结果。
 * @property context 应用级 Context，用于查询本地网络授权，以及构造并提交显式前台服务启动和停止指令。
 */
@Singleton
class ForegroundServiceGatewayImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val diagnosticLogRepository: InMemoryDiagnosticLogRepository,
) : ForegroundServiceGateway {

    // 本地网络权限检查

    /**
     * 检查当前系统是否已授予本地网络权限；不要求此权限的旧版本系统直接视为允许。
     *
     * @return Android 37 之前直接返回 true，其余版本返回 ACCESS_LOCAL_NETWORK 当前是否获准；不主动申请权限。
     */
    override fun hasNetworkPermission(): Boolean {

        val hasPermission = Build.VERSION.SDK_INT < 37 ||
            ContextCompat.checkSelfPermission(
                context,
                "android.permission.ACCESS_LOCAL_NETWORK",
            ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {

            diagnosticLogRepository.record(
                level = DiagnosticLogLevel.Warning,
                message = "未授予局域网访问权限，设备发现和传输不可用",
            )

        }
        return hasPermission

    }

    // 持续接收服务启停

    /**
     * 通过 Android 前台服务入口启动持续接收，并将平台启动异常转换为运行时领域错误。
     *
     * @return 系统启动请求成功提交时为 Ok；平台拒绝或调用异常时为运行时领域错误，服务实际运行状态由其生命周期回调同步。
     */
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
            createForegroundTransferServiceIntent(),
        )

    }
        .recordServiceRequest(action = "启动")

    /**
     * 请求系统停止持续接收服务，并将平台停止异常转换为运行时领域错误。
     *
     * @return 系统停止调用正常结束时为 Ok，即使当前没有服务实例也视为成功；平台调用异常时返回运行时领域错误。
     */
    override fun stopForegroundService(): Result<Unit, RuntimeError> = catchingResult(
        mapError = { error ->

            RuntimeError(
                message = error.localizedMessage ?: "前台服务停止失败，请重试",
                cause = error,
            )

        },
    ) {

        context.stopService(createForegroundTransferServiceIntent())
        Unit

    }
        .recordServiceRequest(action = "停止")

    /** 这里只记录系统是否接受启停请求，服务真实状态仍由生命周期回调提供。 */
    private fun Result<Unit, RuntimeError>.recordServiceRequest(
        action: String,
    ): Result<Unit, RuntimeError> {

        diagnosticLogRepository.record(
            level = if (isOk) DiagnosticLogLevel.Debug else DiagnosticLogLevel.Error,
            message = if (isOk) "已请求${action}前台服务" else "无法请求${action}前台服务",
        )
        return this

    }

    // 服务系统入口构造

    /**
     * 构造指向接收前台服务的显式 Intent，供启动和停止操作共用。
     *
     * @return 指向当前应用包下 TransferService 的显式 Intent，避免通过隐式服务查找启动其他组件。
     */
    private fun createForegroundTransferServiceIntent(): Intent =
        Intent()
            .setClassName(
                context.packageName,
                "com.baidaidai.nativesend.service.receiver.TransferService",
            )

}
