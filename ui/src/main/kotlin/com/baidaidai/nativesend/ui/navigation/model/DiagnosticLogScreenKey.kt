package com.baidaidai.nativesend.ui.navigation.model

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** 设置的二级页面，返回时保留原设置页位置，不占用底栏目的地。 */
@Serializable
data object DiagnosticLogScreenKey : NavKey
