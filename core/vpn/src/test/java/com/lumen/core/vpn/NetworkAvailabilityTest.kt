package com.lumen.core.vpn

import com.lumen.core.vpn.NetworkAvailability.TransportSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkAvailabilityTest {

    @Test
    fun returnsFalseWhenWifiAndMobileDataAreOff() {
        assertFalse(NetworkAvailability.hasPhysicalInternet(null, emptyList()))
        assertFalse(
            NetworkAvailability.hasPhysicalInternet(
                activeCaps = TransportSnapshot(hasInternet = false, notVpn = true),
                allNetworkCaps = emptyList()
            )
        )
    }

    @Test
    fun ignoresVpnOnlyInterfacesWithoutUnderlyingPhysicalInternet() {
        val vpnOnly = TransportSnapshot(hasInternet = true, notVpn = false)
        assertFalse(NetworkAvailability.hasPhysicalInternet(vpnOnly, listOf(vpnOnly)))
    }

    @Test
    fun returnsTrueWhenPhysicalWifiOrCellularTransportHasInternet() {
        val cellular = TransportSnapshot(hasInternet = true, notVpn = true)
        assertTrue(NetworkAvailability.hasPhysicalInternet(cellular, emptyList()))
        assertTrue(NetworkAvailability.hasPhysicalInternet(null, listOf(cellular)))
    }
}
