package com.lumen.app.foxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address
import java.net.InetAddress

class FoxyEdgeScannerTest {

    @Test
    fun cityLabelOnlyForFastlyCityEdges() {
        assertEquals("bkk228", FoxyEdgeScanner.cityLabel("bkk228.m1.fastly-masque.net"))
        assertEquals("ehrd229", FoxyEdgeScanner.cityLabel(" EHRD229.m1.fastly-masque.net "))
        assertNull(FoxyEdgeScanner.cityLabel("vpn.mozilla.org"))
        assertNull(FoxyEdgeScanner.cityLabel("23.235.42.35"))
    }

    @Test
    fun parsesServedByHeader() {
        val raw = "HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 19\r\nX-Served-By: cache-rtm-ehrd2290020\r\n\r\n"
        assertEquals("rtm-ehrd2290020", FoxyEdgeScanner.parseServedBy(raw))
        assertNull(FoxyEdgeScanner.parseServedBy("HTTP/1.1 200 OK\r\n\r\n"))
    }

    @Test
    fun matchesOnlyTheSameCityPop() {
        assertTrue(FoxyEdgeScanner.servedByMatchesCity("rtm-ehrd2290020", "ehrd229"))
        assertTrue(FoxyEdgeScanner.servedByMatchesCity("bkk2280039", "bkk228"))
        assertTrue(FoxyEdgeScanner.servedByMatchesCity("chi-klot8100150", "klot810"))
        assertFalse(FoxyEdgeScanner.servedByMatchesCity("sof1510055", "bkk228"))
        assertFalse(FoxyEdgeScanner.servedByMatchesCity("bkk2280039", "bkk22"))
        assertFalse(FoxyEdgeScanner.servedByMatchesCity("bru1480024", "ehrd229"))
    }

    @Test
    fun prefixIsTheSlash24() {
        val ip = InetAddress.getByName("23.235.42.17") as Inet4Address
        assertEquals("23.235.42", FoxyEdgeScanner.prefixOf(ip))
    }

    @Test
    fun countryLabelOnlyForCountryEdges() {
        assertEquals("us", FoxyEdgeScanner.countryLabel("us.m1.fastly-masque.net"))
        assertNull(FoxyEdgeScanner.countryLabel("bkk228.m1.fastly-masque.net"))
        assertNull(FoxyEdgeScanner.countryLabel("us.example.com"))
    }
}
