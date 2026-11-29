package com.shilapi.xcertplay.fyt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class FytBtBridgeProtocolTest {
    @Test fun aRequestNamesThePhoneAndService() {
        val line = FytBtBridgeProtocol.request("AA:BB:CC:DD:EE:FF", "00000000-deca-fade-deca-deafdecacafe")
        val request = FytBtBridgeProtocol.parseRequest(line)
        assertEquals("AA:BB:CC:DD:EE:FF", request?.address)
        assertEquals("00000000-deca-fade-deca-deafdecacafe", request?.serviceUuid)
    }

    @Test fun aClosedProbeIsNotARequest() {
        assertNull(FytBtBridgeProtocol.parseRequest(""))
        assertNull(FytBtBridgeProtocol.parseRequest("DIPLAY-BT1 not-a-mac uuid"))
    }

    @Test fun anErrorStaysOnOneLine() {
        assertEquals("ERR bluetooth refused\n", FytBtBridgeProtocol.error("bluetooth\nrefused"))
    }

    @Test fun readingTheReplyLeavesTheBytesAfterIt() {
        val input = ByteArrayInputStream("OK\nrest".toByteArray())
        assertEquals("OK", FytBtBridgeProtocol.readLine(input))
        assertEquals("rest", String(input.readBytes()))
    }
}
