package com.baidaidai.nativesend.domain.runtime.gateway

import com.baidaidai.nativesend.domain.runtime.error.RuntimeError
import com.github.michaelbull.result.Result

/** 封装 Android 本地网络权限检查与前台服务启动、停止的领域契约。 */
interface ForegroundServiceGateway {

    /**
     * 检查当前本地网络权限是否允许启动接收服务。
     *
     * @return 当前 Android 版本要求的本地网络授权是否满足。
     */
    fun hasNetworkPermission(): Boolean

    /**
     * 请求系统启动持续接收服务，平台异常转换为运行时领域错误。
     *
     * @return 启动请求是否成功提交给系统；此结果不代表服务已经运行，实际状态由服务回调同步。
     */
    fun startForegroundService(): Result<Unit, RuntimeError>

    /**
     * 请求系统停止持续接收服务，失败返回运行时领域错误。
     *
     * @return 停止请求的执行结果；系统调用异常时返回运行时领域错误。
     */
    fun stopForegroundService(): Result<Unit, RuntimeError>

}
