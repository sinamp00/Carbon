package com.lumen.ui

import com.lumen.ui.screens.DashboardStyle
import com.lumen.ui.screens.FoxyUiState
import com.lumen.ui.screens.IRAN_DIRECT_DNS
import com.lumen.ui.screens.NavBarStyle
import com.lumen.ui.screens.NetworkInfoText
import com.lumen.ui.screens.SettingsUiState
import com.lumen.ui.screens.foxyDnsProviderLabel
import com.lumen.ui.screens.foxyHttpVersionLabel
import com.lumen.ui.screens.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterfaceCustomizationTest {

    @Test
    fun foxyHttpVersionLabelsCoverHttp3Http2AndHttp1() {
        assertEquals("HTTP/3 (QUIC)", foxyHttpVersionLabel("HTTP_3"))
        assertEquals("HTTP/2", foxyHttpVersionLabel("HTTP_2"))
        assertEquals("HTTP/1.1", foxyHttpVersionLabel("HTTP_1_1"))
    }

    @Test
    fun dashboardAndNavBarStylesExposeRequestedOptions() {
        assertTrue(DashboardStyle.OLD in DashboardStyle.entries)
        assertTrue(DashboardStyle.EASY in DashboardStyle.entries)
        assertEquals(
            setOf(NavBarStyle.EXPRESSIVE, NavBarStyle.FULL_SIZE, NavBarStyle.MINIMAL),
            NavBarStyle.entries.toSet()
        )
        val defaults = SettingsUiState()
        assertEquals(DashboardStyle.OLD, DashboardStyle.entries.first())
        assertEquals(DashboardStyle.OLD, defaults.dashboardStyle)
        assertEquals(NavBarStyle.EXPRESSIVE, defaults.navBarStyle)
        assertFalse(defaults.tourCompleted)
        assertEquals("0" to "B", com.lumen.ui.screens.formatDashboardVolume(0L))
        assertEquals("512" to "KB", com.lumen.ui.screens.formatDashboardVolume(512L * 1024L))
        assertEquals("24.5" to "MB", com.lumen.ui.screens.formatDashboardVolume((24.5 * 1024 * 1024).toLong()))
        assertEquals("1.50" to "GB", com.lumen.ui.screens.formatDashboardVolume((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun localizedStringsPopulateTourNavBarOldOfflineAndFoxyKeys() {
        for (lang in listOf("en", "ru", "zh", "fa")) {
            val s = stringsForLanguage(lang)
            assertTrue("$lang dashboardStyleOld blank", s.dashboardStyleOld.isNotBlank())
            assertTrue("$lang dashboardStyleEasy blank", s.dashboardStyleEasy.isNotBlank())
            assertTrue("$lang navBarStyleTitle blank", s.navBarStyleTitle.isNotBlank())
            assertTrue("$lang navBarStyleExpressive blank", s.navBarStyleExpressive.isNotBlank())
            assertTrue("$lang navBarStyleFullSize blank", s.navBarStyleFullSize.isNotBlank())
            assertTrue("$lang navBarStyleMinimal blank", s.navBarStyleMinimal.isNotBlank())
            assertTrue("$lang showTourAgain blank", s.showTourAgain.isNotBlank())
            assertTrue("$lang showTourAgainDesc blank", s.showTourAgainDesc.isNotBlank())
            assertTrue("$lang tourConnectTitle blank", s.tourConnectTitle.isNotBlank())
            assertTrue("$lang tourFoxyTitle blank", s.tourFoxyTitle.isNotBlank())
            assertTrue("$lang offlineConnectBlocked blank", s.offlineConnectBlocked.isNotBlank())
            assertTrue("$lang offlineConnectionLost blank", s.offlineConnectionLost.isNotBlank())
            assertTrue("$lang offlinePingUnavailable blank", s.offlinePingUnavailable.isNotBlank())
            assertTrue("$lang foxyTitle blank", s.foxyTitle.isNotBlank())
        }
        val fa = stringsForLanguage("fa")
        assertFalse(fa.showTourAgain.contains("تور") && fa.showTourAgain.contains("لوکیشن"))
        assertFalse(fa.offlineConnectBlocked.contains("می‌باشد"))
    }

    @Test
    fun foxyBootstrapAndNetworkTranslationsAreConsistent() {
        assertEquals("ALIDNS", FoxyUiState().bootstrapDnsProvider)
        assertEquals("ALIDNS (223.5.5.5)", foxyDnsProviderLabel("ALIDNS"))
        assertEquals("DNSPOD (1.12.12.12)", foxyDnsProviderLabel("DNSPOD"))
        assertTrue(IRAN_DIRECT_DNS.contains("https://223.5.5.5/dns-query"))
        assertTrue(IRAN_DIRECT_DNS.contains("https://1.12.12.12/dns-query"))

        for (lang in listOf("en", "ru", "zh", "fa")) {
            NetworkInfoText.entries.forEach { key ->
                assertTrue("$lang $key blank", key.inLanguage(lang).isNotBlank())
            }
        }
        NetworkInfoText.entries.forEach { key ->
            assertFalse("AI tell in ${key.inLanguage("fa")}", key.inLanguage("fa").contains("می‌باشد"))
        }
    }

    @Test
    fun interfaceTextCoversAllFourLanguagesCleanly() {
        for (lang in listOf("en", "ru", "zh", "fa", "fa-IR")) {
            com.lumen.ui.screens.InterfaceText.entries.forEach { entry ->
                val text = entry.inLanguage(lang)
                assertTrue("$lang $entry blank", text.isNotBlank())
                assertFalse("AI tell in $lang $entry: $text", text.contains("می‌باشد"))
            }
        }
    }

    @Test
    fun barcelonaAndGtaViPresetsExposeLocalizedLabelsAndEntries() {
        assertTrue(com.lumen.ui.screens.ThemePreset.BARCELONA in com.lumen.ui.screens.ThemePreset.entries)
        assertTrue(com.lumen.ui.screens.ThemePreset.GTA_VI in com.lumen.ui.screens.ThemePreset.entries)
        for (lang in listOf("en", "ru", "zh", "fa")) {
            val strings = stringsForLanguage(lang)
            assertTrue(com.lumen.ui.screens.themeDisplayName(com.lumen.ui.screens.ThemePreset.BARCELONA, strings).isNotBlank())
            assertTrue(com.lumen.ui.screens.themeDisplayName(com.lumen.ui.screens.ThemePreset.GTA_VI, strings).isNotBlank())
            assertTrue(com.lumen.ui.screens.InterfaceText.BARCELONA_DESC.inLanguage(lang).isNotBlank())
            assertTrue(com.lumen.ui.screens.InterfaceText.GTA_VI_DESC.inLanguage(lang).isNotBlank())
        }
    }
}
