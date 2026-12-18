package com.novarestrain.gamepad.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UdpControllerClientTest {
    @Test
    fun parsesDiscoverReplyWithHostnameAndOs() {
        val parsed = UdpControllerClient.parseDiscoverReply(
            msg = "NOVARESTRAIN_HERE|MY-GAMING-PC|Windows",
            serverId = "udp:WIFI:test",
            transport = ConnectionTransport.WIFI,
        )
        assertEquals("MY-GAMING-PC", parsed?.pcName)
        assertEquals("Windows", parsed?.osName)
        assertEquals("udp:WIFI:test", parsed?.id)
        assertEquals(ConnectionTransport.WIFI, parsed?.transport)
    }

    @Test
    fun rejectsUnknownDiscoverReply() {
        assertNull(
            UdpControllerClient.parseDiscoverReply(
                msg = "OTHER_PROTOCOL",
                serverId = "udp:WIFI:test",
                transport = ConnectionTransport.WIFI,
            )
        )
    }

    @Test
    fun identifiesUsbTetheringInterfaces() {
        assertTrue(UdpControllerClient.isUsbInterfaceName("rndis0"))
        assertTrue(UdpControllerClient.isUsbInterfaceName("usb0"))
        assertTrue(UdpControllerClient.isUsbInterfaceName("ncm0"))
        assertFalse(UdpControllerClient.isUsbInterfaceName("wlan0"))
        assertFalse(UdpControllerClient.isUsbInterfaceName("rmnet_data0"))
    }
}
