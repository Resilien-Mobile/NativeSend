package com.baidaidai.nativesend.domain.runtime.gateway

import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.github.michaelbull.result.Result

/** 封装 Android 本地网络权限检查与前台服务启动、停止的领域契约。 */
interface ForegroundServiceGateway {

    /**
     * 查询本机当前是否具备局域网访问授权，不弹出系统申请界面。
     *
     * ```kotlin
     * val hasPermission = foregroundServiceGateway.hasNetworkPermission()
     * ```
     *
     * @return 已授权或当前系统无需单独授权时为 true，缺少必要授权时为 false。
     */
    fun hasNetworkPermission(): Boolean

    /**
     * 请求系统启动持续接收服务。应用应在界面可见、用户已启用且本地网络权限满足时发起请求。
     *
     * ```kotlin
     * val startupResult = foregroundServiceGateway.startForegroundService()
     * ```
     *
     * @return 请求已提交时成功，平台拒绝或调用失败返回 [RuntimeError]。服务是否已运行以生命周期回调为准。
     */
    fun startForegroundService(): Result<Unit, RuntimeError>

    /**
     * 请求系统停止持续接收服务。调用方另行决定是否保留用户偏好，以及界面可见时是否继续监听。
     *
     * ```kotlin
     * val stopResult = foregroundServiceGateway.stopForegroundService()
     * ```
     *
     * @return 请求正常结束或当前无服务实例时成功，系统调用失败返回 [RuntimeError]。
     */
    fun stopForegroundService(): Result<Unit, RuntimeError>

}
