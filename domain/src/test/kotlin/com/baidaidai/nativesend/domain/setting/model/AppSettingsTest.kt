package com.baidaidai.nativesend.domain.setting.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @Test
    fun freshSettingsRequireExplicitConsentForAutomaticAndBackgroundReception() {
        val settings = AppSettings()
        assertTrue(settings.isReceiveEnabled)
        assertFalse(settings.isAutoSaveEnabled)
        assertFalse(settings.isForegroundServiceEnabled)
        assertFalse(settings.isReceiveNotificationEnabled)
        assertFalse(settings.shouldSaveAutomatically)
    }

    @Test
    fun stoppingTheForegroundServerRestoresTheIndependentAutomaticSavePreference() {
        val manual = AppSettings(isAutoSaveEnabled = false)
        val server = manual.copy(isForegroundServiceEnabled = true)
        assertTrue(server.shouldSaveAutomatically)
        assertFalse(server.isAutoSaveEnabled)
        assertFalse(server.copy(isForegroundServiceEnabled = false).shouldSaveAutomatically)

        val automatic = AppSettings(isAutoSaveEnabled = true)
        val automaticServer = automatic.copy(isForegroundServiceEnabled = true)
        assertTrue(automaticServer.copy(isForegroundServiceEnabled = false).shouldSaveAutomatically)
    }
}
