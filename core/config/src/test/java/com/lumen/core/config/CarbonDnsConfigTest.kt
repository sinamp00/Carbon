package com.lumen.core.config

import com.lumen.core.config.carbon.CarbonProfiles
import com.lumen.core.config.parser.LinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CarbonDnsConfigTest {

    @Test
    fun `carbon profiles exposes configurable smart dns node`() {
        val meta = CarbonProfiles.findProtocol("drnet-dns")
        assertNotNull(meta)
        assertEquals("178.22.122.100", meta!!.server)
        assertEquals(53, meta.port)
        assertEquals("78.157.42.100", meta.extraOutbound["secondary_dns"])
        assertTrue(CarbonProfiles.isDrNetProtocol("drnet-dns"))

        val faDefault = CarbonProfiles.defaultNodes(isFa = true).first { it.scheme == "drnet-dns" }
        assertEquals("دی‌ان‌اس ضدتحریم", faDefault.name)
        assertEquals("78.157.42.100", faDefault.outbound["secondary_dns"])
    }

    @Test
    fun `link parser parses custom drnet dns and serverless share links`() {
        val (nodes, errors) = LinkParser.parseLinksText(
            """
            drnet-dns://10.202.10.10:53?secondary_dns=10.202.10.11#Radar%20Game
            drnet-dns://1.1.1.1:53#Cloudflare%20Only
            drnet-serverless-lead://9.9.9.9:443#Quad9%20Lead
            """.trimIndent()
        )
        assertTrue("Unexpected parse errors: $errors", errors.isEmpty())
        assertEquals(3, nodes.size)

        val radar = nodes[0]
        assertEquals("drnet-dns", radar.scheme)
        assertEquals("10.202.10.10", radar.server)
        assertEquals(53, radar.port)
        assertEquals("Radar Game", radar.name)
        assertEquals("10.202.10.11", radar.outbound["secondary_dns"])

        val singleDns = nodes[1]
        assertEquals("1.1.1.1", singleDns.server)
        assertFalse(singleDns.outbound.containsKey("secondary_dns"))

        val lead = nodes[2]
        assertEquals("drnet-serverless-lead", lead.scheme)
        assertEquals("9.9.9.9", lead.server)
        assertEquals("serverless", lead.outbound["engine"])
        assertEquals("lead", lead.outbound["shape"])
    }
}
