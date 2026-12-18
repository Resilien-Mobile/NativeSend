package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.runtime.gateway.ForegroundServiceGateway
import javax.inject.Inject

/**
 * 读取当前 Android 本地网络访问权限是否已满足。
 *
 * @property foregroundServiceGateway 提供当前 Android 本地网络权限判断的运行环境适配接口。
 */
class HasNetworkPermissionUseCase @Inject constructor(
    private val foregroundServiceGateway: ForegroundServiceGateway,
) {

    /**
     * 读取当前 Android 本地网络访问权限是否已满足。
     *
     * @return 当前系统版本要求的本地网络权限是否全部满足。
     */
    operator fun invoke() = foregroundServiceGateway.hasNetworkPermission()

}
