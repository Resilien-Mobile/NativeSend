package com.baidaidai.nativesend.ui.screen

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.baidaidai.nativesend.ui.component.common.ScreenContent
import com.baidaidai.nativesend.ui.component.common.receiveDirectoryLabel
import com.baidaidai.nativesend.ui.component.settingScreen.DeviceNetworkSettings
import com.baidaidai.nativesend.ui.component.settingScreen.FileAndDisplaySettings
import com.baidaidai.nativesend.ui.component.settingScreen.ReceiveModeSettings
import com.baidaidai.nativesend.ui.component.settingScreen.SettingScreenFooter
import com.baidaidai.nativesend.ui.model.NativeSendSettingScreenViewModel
import com.baidaidai.nativesend.ui.uistate.SettingScreenDialog

/**
 * 观察偏好与前台服务状态，按设备、接收策略、文件与显示分组展示设置。
 *
 * @param nativeSendSettingScreenViewModel 根布局提供的设置实例，负责同步偏好并协调权限请求。
 * @param onShowDiagnosticLog 由根布局打开运行日志二级页面。
 * @param contentPadding 根布局提供的内容避让，由页面滚动容器处理顶部和随内容滚动的底部留白。
 */
@Composable
fun SettingScreen(
    nativeSendSettingScreenViewModel: NativeSendSettingScreenViewModel,
    onShowDiagnosticLog: () -> Unit,
    contentPadding: PaddingValues,
) {

    // 等待首次读取完成，避免把默认值展示为用户已保存的偏好
    val settingScreenPreferences = nativeSendSettingScreenViewModel.settingScreenPreferences
        .collectAsStateWithLifecycle()
        .value ?: return
    val isForegroundServiceRunning by nativeSendSettingScreenViewModel.isForegroundServiceRunning
        .collectAsStateWithLifecycle()
    val localIpAddress by nativeSendSettingScreenViewModel.localIpAddress
        .collectAsStateWithLifecycle()

    ScreenContent(contentPadding = contentPadding) {

        // 设备身份、网络与接收权限
        DeviceNetworkSettings(
            appSettings = settingScreenPreferences,
            localIpAddress = localIpAddress,
            onEditAlias = {

                nativeSendSettingScreenViewModel.showDialog(dialog = SettingScreenDialog.Alias)

            },
            onEditPort = {

                nativeSendSettingScreenViewModel.showDialog(dialog = SettingScreenDialog.Port)

            },
            onUpdateVpnBypassEnabled = nativeSendSettingScreenViewModel::updateVpnBypassEnabled,
            onReceiveEnabledChange = nativeSendSettingScreenViewModel::updateReceiveEnabled,
        )

        // 接收策略与前台服务
        ReceiveModeSettings(
            appSettings = settingScreenPreferences,
            isForegroundServiceRunning = isForegroundServiceRunning,
            onAutoSaveChange = nativeSendSettingScreenViewModel::updateAutoSave,
            onForegroundServiceChange = nativeSendSettingScreenViewModel::updateForegroundServiceEnabled,
            onHiddenFromRecentsChange = nativeSendSettingScreenViewModel::updateHiddenFromRecents,
            onReceiveNotificationsChange = nativeSendSettingScreenViewModel::updateReceiveNotificationsEnabled,
        )

        // 保存位置、窗口行为与界面配色
        FileAndDisplaySettings(
            receiveDirectory = receiveDirectoryLabel(uri = settingScreenPreferences.saveTreeUri),
            isKeepScreenOnEnabled = settingScreenPreferences.isKeepScreenOnEnabled,
            isDynamicColorEnabled = settingScreenPreferences.isDynamicColorEnabled,
            onChooseReceiveDirectory = nativeSendSettingScreenViewModel::chooseReceiveDirectory,
            onKeepScreenOnChange = nativeSendSettingScreenViewModel::updateKeepScreenOn,
            onDynamicColorEnabledChange = nativeSendSettingScreenViewModel::updateDynamicColorEnabled,
        )

        // 诊断与应用信息
        SettingScreenFooter(
            onShowDiagnosticLog = onShowDiagnosticLog,
            onShowAbout = {

                nativeSendSettingScreenViewModel.showDialog(dialog = SettingScreenDialog.About)

            },
        )

    }

}
