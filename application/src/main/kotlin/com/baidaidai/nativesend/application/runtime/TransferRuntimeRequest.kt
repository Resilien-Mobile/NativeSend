package com.baidaidai.nativesend.application.runtime

import com.baidaidai.nativesend.domain.setting.model.AppSettings

/**
 * 一次接收运行策略计算所需的配置、界面可见性、权限与前台服务状态快照。
 *
 * @property appSettings 本次计算所使用的完整持久化偏好，包含接收开关、监听端口和前台服务开关。
 * @property isApplicationVisible 宿主界面当前是否可见；普通监听及前台服务首次启动以此为依据。
 * @property hasLocalNetworkPermission 当前系统要求的本地网络权限是否满足；不满足时关闭接收与前台服务。
 * @property isForegroundServiceRunning Android 前台服务实际运行状态，与配置中的启用意愿分别记录。
 */
data class TransferRuntimeRequest(
    val appSettings: AppSettings,
    val isApplicationVisible: Boolean,
    val hasLocalNetworkPermission: Boolean,
    val isForegroundServiceRunning: Boolean,
)
