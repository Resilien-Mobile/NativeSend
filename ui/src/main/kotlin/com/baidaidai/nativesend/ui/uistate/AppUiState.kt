package com.baidaidai.nativesend.ui.uistate

import com.baidaidai.nativesend.domain.setting.model.AppSettings
import com.baidaidai.nativesend.domain.transfer.model.SharedFile
import com.baidaidai.nativesend.domain.transfer.model.TransferRecord
import com.baidaidai.nativesend.domain.transfer.model.TransferState

data class AppUiState(
    val tab: AppTab = AppTab.Send,
    val transferState: TransferState = TransferState(),
    val selectedFiles: List<SharedFile> = emptyList(),
    val history: List<TransferRecord> = emptyList(),
    val appSettings: AppSettings = AppSettings(),
    val isRefreshing: Boolean = false,
    val message: String? = null,
    val hasNetworkPermission: Boolean = true,
    val isForegroundServiceRunning: Boolean = false,
)
