package com.example

import com.example.data.network.NetworkTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkToolsTest {
    @Test fun subnet24() {
        val info = NetworkTools.subnet("192.168.1.50", 24)!!
        assertEquals("192.168.1.0", info.network)
        assertEquals("192.168.1.255", info.broadcast)
        assertEquals(254L, info.usableHosts)
        assertEquals("255.255.255.0", info.netmask)
    }
    @Test fun subnetInvalid() {
        assertNull(NetworkTools.subnet("999.1.1.1", 24))
        assertNull(NetworkTools.subnet("192.168.1.1", 33))
    }
    @Test fun macAndMagicPacket() {
        val mac = NetworkTools.parseMac("AA:BB:CC:DD:EE:FF")!!
        assertEquals(6, mac.size)
        val packet = NetworkTools.magicPacket(mac)
        assertEquals(102, packet.size)
        assertTrue(packet.take(6).all { it == 0xFF.toByte() })
        assertNull(NetworkTools.parseMac("ZZ:BB"))
    }
    @Test fun channels() {
        assertEquals(1, NetworkTools.channelFromFrequency(2412))
        assertEquals(6, NetworkTools.channelFromFrequency(2437))
        assertEquals(11, NetworkTools.channelFromFrequency(2462))
        assertEquals(36, NetworkTools.channelFromFrequency(5180))
        assertEquals(11, NetworkTools.recommend24Channel(listOf(1, 1, 6, 6)))
    }
    @Test fun vendor() {
        assertTrue(NetworkTools.macVendor("4C:5E:0C:01:02:03").contains("MikroTik"))
        assertTrue(NetworkTools.macVendor("02:11:22:33:44:55").contains("عشوائي"))
    }

    @Test fun routerPanelHttp() {
        assertEquals("http://192.168.1.1", NetworkTools.routerPanelHttpUrl("192.168.1.1", 80))
        assertEquals("http://192.168.1.1", NetworkTools.routerPanelHttpUrl("192.168.1.1", 443))
        assertEquals("http://192.168.1.1:8080", NetworkTools.routerPanelHttpUrl("192.168.1.1", 8080))
        assertEquals(
            "http://192.168.1.1/login?next=/home",
            NetworkTools.downgradeHttpsToHttp("https://192.168.1.1/login?next=/home"),
        )
        assertEquals(
            "http://192.168.1.1:8080/",
            NetworkTools.downgradeHttpsToHttp("https://192.168.1.1:8443/"),
        )
        assertNull(NetworkTools.downgradeHttpsToHttp("http://192.168.1.1/"))
        assertEquals(
            "https://192.168.1.1/",
            NetworkTools.upgradeHttpToHttps("http://192.168.1.1/"),
        )
    }
}
