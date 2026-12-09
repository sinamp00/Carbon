package com.lumen.ui

import com.lumen.ui.components.CountryFlagHelper
import com.lumen.ui.screens.MozillaNodeNaming
import com.lumen.ui.screens.NodeUiModel
import com.lumen.ui.screens.ServerListQuery
import com.lumen.ui.screens.localizedName
import com.lumen.ui.screens.localizedProtocol
import com.lumen.ui.screens.prepareServerList
import com.lumen.ui.screens.stringsForLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MozillaNodeNamingTest {
    @Test
    fun showsOnlyCountryNameWithoutCityOrBrandPrefix() {
        val node = NodeUiModel(
            id = "foxy:de",
            name = "Carbon · DE · Frankfurt",
            protocol = "foxy",
            server = "45.83.220.14",
            port = 2499,
            countryCode = "DE",
            displayProtocol = "CARBON"
        )
        assertEquals("آلمان", node.localizedName(stringsForLanguage("fa")))
        assertEquals("Germany", node.localizedName(stringsForLanguage("en")))
        assertEquals("کربن", node.localizedProtocol(stringsForLanguage("fa")))
        assertEquals("Carbon", node.localizedProtocol(stringsForLanguage("en")))
    }

    @Test
    fun staysIdempotentAcrossLanguageSwitchesAndHandlesCityNamedEntries() {
        val deSameName = NodeUiModel(
            id = "foxy:de",
            name = "Mozilla · DE · Germany",
            protocol = "foxy",
            server = "63.245.219.46",
            port = 2499,
            countryCode = "DE",
            displayProtocol = "MOZILLA"
        )
        val faName = deSameName.localizedName(stringsForLanguage("fa"))
        assertEquals("آلمان", faName)

        val toggledBack = deSameName.copy(name = faName).localizedName(stringsForLanguage("en"))
        assertEquals("Germany", toggledBack)

        val nyc = NodeUiModel(
            id = "foxy:us",
            name = "Mozilla · US · New York, NY",
            protocol = "foxy",
            server = "198.51.100.2",
            port = 2499,
            countryCode = "US",
            displayProtocol = "MOZILLA"
        )
        val nycFa = nyc.localizedName(stringsForLanguage("fa"))
        assertEquals("آمریکا", nycFa)
        assertEquals("United States", nyc.copy(name = nycFa).localizedName(stringsForLanguage("en")))
    }

    @Test
    fun mozillaIconUsesCountryFlagWhileBuiltinProtocolsKeepNonCountryEmoji() {
        val node = NodeUiModel(
            id = "foxy:de",
            name = "آلمان",
            protocol = "foxy",
            server = "63.245.219.46",
            port = 2499,
            countryCode = "DE",
            displayProtocol = "CARBON"
        )
        assertEquals("🇩🇪", CountryFlagHelper.getProtocolOrNodeEmoji(node.name, node.displayProtocol, node.countryCode))

        val gool = NodeUiModel(
            id = "drnet:gool",
            name = "گول وارپ",
            protocol = "gool",
            server = "1.1.1.1",
            port = 443,
            countryCode = "",
            displayProtocol = "GOOL"
        )
        assertEquals("🌐", CountryFlagHelper.getProtocolOrNodeEmoji(gool.name, gool.displayProtocol, gool.countryCode))

        val enHit = prepareServerList(listOf(node), ServerListQuery(group = "all", text = "Germany"))
        assertEquals(listOf("foxy:de"), enHit.visible.map { it.id })

        val countryHit = prepareServerList(listOf(node), ServerListQuery(group = "all", text = "آلمان"))
        assertEquals(listOf("foxy:de"), countryHit.visible.map { it.id })

        assertTrue(MozillaNodeNaming.searchKeywords(node).contains("Germany"))
    }
}
