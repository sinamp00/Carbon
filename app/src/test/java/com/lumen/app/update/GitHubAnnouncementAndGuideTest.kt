package com.lumen.app.update

import com.lumen.ui.screens.CarbonAnnouncementLevel
import com.lumen.ui.screens.DirectBypassProtocolGuide
import com.lumen.ui.screens.DirectProtocolKind
import com.lumen.ui.screens.NodeUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubAnnouncementAndGuideTest {

    @Test
    fun parsesActiveBilingualAnnouncementAndRejectsDisabledTemplate() {
        val disabledTemplate = """
            {
              "active": false,
              "id": "2026-11-25-server-status",
              "level": "warning",
              "title_fa": "اطلاعیه وضعیت سرورها",
              "message_fa": "سرور آلمان موقتاً قطع است."
            }
        """.trimIndent()
        assertNull(GitHubAnnouncementClient.parseJson(disabledTemplate))

        val activeNotice = """
            {
              "active": true,
              "id": "outage-de-1",
              "level": "critical",
              "title_fa": "اختلال سرور آلمان",
              "message_fa": "سرور آلمان در حال تعمیر است؛ از مسک توربو استفاده کنید.",
              "title_en": "Germany Outage",
              "message_en": "Germany node is under maintenance; please use MASQUE Turbo."
            }
        """.trimIndent()
        val parsed = GitHubAnnouncementClient.parseJson(activeNotice)
        assertNotNull(parsed)
        assertEquals("outage-de-1", parsed!!.id)
        assertEquals(CarbonAnnouncementLevel.CRITICAL, parsed.level)
        assertEquals("اختلال سرور آلمان", parsed.localizedTitle(isFa = true))
        assertEquals("Germany Outage", parsed.localizedTitle(isFa = false))

        val shorthand = """{"message": "سرور فنلاند موقتاً قطع شده، از هلند استفاده کنید"}"""
        val shortParsed = GitHubAnnouncementClient.parseJson(shorthand)
        assertNotNull(shortParsed)
        assertEquals("اطلاعیه کربن", shortParsed!!.localizedTitle(isFa = true))
        assertTrue(shortParsed.id.isNotBlank())
    }

    @Test
    fun classifiesDirectNonVpnProtocolsWithoutFlaggingFullVpnNodes() {
        val dnsNode = NodeUiModel(
            id = "drnet:drnet-dns",
            name = "Smart DNS",
            protocol = "drnet-dns",
            server = "178.22.122.100",
            port = 53,
            displayProtocol = "DNS"
        )
        val sniNode = NodeUiModel(
            id = "drnet:drnet-serverless-split",
            name = "SNI Split",
            protocol = "drnet-serverless-split",
            server = "94.140.14.14",
            port = 443,
            displayProtocol = "SNI SPLIT"
        )
        val serverlessNode = NodeUiModel(
            id = "drnet:drnet-serverless-lead",
            name = "Serverless TLS",
            protocol = "drnet-serverless-lead",
            server = "8.8.8.8",
            port = 443,
            displayProtocol = "TLS LEAD"
        )
        val masqueNode = NodeUiModel(
            id = "drnet:drnet-masque-h2",
            name = "MASQUE Turbo",
            protocol = "drnet-masque-h2",
            server = "162.159.198.60",
            port = 443,
            displayProtocol = "MASQUE H2"
        )

        val vlessNamedDns = NodeUiModel(
            id = "sub-1:node-dns",
            name = "Germany DNS VLESS",
            protocol = "vless",
            server = "de.example.com",
            port = 443,
            displayProtocol = "VLESS"
        )

        assertEquals(DirectProtocolKind.SMART_DNS, DirectBypassProtocolGuide.classify(dnsNode))
        assertEquals(DirectProtocolKind.SNI_SPLIT, DirectBypassProtocolGuide.classify(sniNode))
        assertEquals(DirectProtocolKind.SERVERLESS_TLS, DirectBypassProtocolGuide.classify(serverlessNode))
        assertNull(DirectBypassProtocolGuide.classify(masqueNode))
        assertNull(DirectBypassProtocolGuide.classify(vlessNamedDns))
        assertFalse(DirectBypassProtocolGuide.isDirectMode(masqueNode))
        assertFalse(DirectBypassProtocolGuide.isDirectMode(vlessNamedDns))
        assertFalse(DirectBypassProtocolGuide.dialogBody(DirectProtocolKind.SMART_DNS, isFa = true).contains("می‌باشد"))
        assertFalse(DirectBypassProtocolGuide.dialogBody(DirectProtocolKind.SNI_SPLIT, isFa = true).contains("می‌باشد"))
    }

    @Test
    fun upgradedServerlessConfigMatchesXray26FragmentSchemaAndRoutesDohThroughFragment() {
        val leadJson = com.lumen.core.engine.AetherEngineDriver.buildServerlessXrayConfig(
            localSocksPort = 10808,
            isSniSplit = false
        )
        val splitJson = com.lumen.core.engine.AetherEngineDriver.buildServerlessXrayConfig(
            localSocksPort = 10809,
            isSniSplit = true
        )
        val parsedLead = org.json.JSONObject(leadJson)
        val parsedSplit = org.json.JSONObject(splitJson)

        assertEquals("dns-internal", parsedLead.getJSONObject("dns").getString("tag"))
        assertEquals("UseIPv4", parsedLead.getJSONObject("dns").getString("queryStrategy"))
        assertTrue(leadJson.contains("https://cloudflare-dns.com/dns-query"))
        assertTrue(leadJson.contains("\"delays\": [\"2-5\", \"3-7\"]"))
        assertTrue(splitJson.contains("\"delays\": [\"1-4\", \"2-6\"]"))
        assertFalse(leadJson.contains("\"delay\": ["))
        assertFalse(leadJson.contains("\"tcpNoDelay\""))
        assertFalse(leadJson.contains("\"localhost\""))
        assertTrue(leadJson.contains("\"178.22.122.100\""))
        assertTrue(leadJson.contains("\"maxSplit\": \"128-256\""))
        assertTrue(leadJson.contains("\"packets\": \"tlshello\""))
        assertTrue(splitJson.contains("\"packets\": \"1-3\""))
        assertEquals(10809, parsedSplit.getJSONArray("inbounds").getJSONObject(0).getInt("port"))
    }
}
