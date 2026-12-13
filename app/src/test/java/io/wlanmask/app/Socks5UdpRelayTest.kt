package io.wlanmask.app

import io.wlanmask.app.net.Socks5UdpRelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 16 checks on the SOCKS5 UDP ASSOCIATE framing (RFC 1928 §7). */
class Socks5UdpRelayTest {

    @Test
    fun ipv4HeaderIsTenBytes() {
        val h = Socks5UdpRelay.buildHeader("1.2.3.4", 443)
        assertEquals(10, h.size)
    }

    @Test
    fun ipv4HeaderHasCorrectAtyp() {
        val h = Socks5UdpRelay.buildHeader("1.2.3.4", 443)
        assertEquals(Socks5UdpRelay.ATYP_IPV4, h[3].toInt())
    }

    @Test
    fun ipv4HeaderEncodesAddress() {
        val h = Socks5UdpRelay.buildHeader("203.0.113.9", 53)
        assertEquals(203.toByte(), h[4])
        assertEquals(0.toByte(), h[5])
        assertEquals(113.toByte(), h[6])
        assertEquals(9.toByte(), h[7])
    }

    @Test
    fun ipv4HeaderEncodesPort() {
        val h = Socks5UdpRelay.buildHeader("1.1.1.1", 0x1234)
        assertEquals(0x12, h[8].toInt())
        assertEquals(0x34, h[9].toInt())
    }

    @Test
    fun headerReservedAndFragAreZero() {
        val h = Socks5UdpRelay.buildHeader("8.8.8.8", 53)
        assertEquals(0, h[0].toInt())
        assertEquals(0, h[1].toInt())
        assertEquals(0, h[2].toInt())
    }

    @Test
    fun ipv6HeaderIsTwentyTwoBytes() {
        val h = Socks5UdpRelay.buildHeader("2001:db8::1", 443)
        assertEquals(22, h.size)
        assertEquals(Socks5UdpRelay.ATYP_IPV6, h[3].toInt())
    }

    @Test
    fun domainHeaderUsesAtypDomain() {
        val h = Socks5UdpRelay.buildHeader("example.com", 443)
        assertEquals(Socks5UdpRelay.ATYP_DOMAIN, h[3].toInt())
    }

    @Test
    fun domainHeaderEncodesLengthAndName() {
        val h = Socks5UdpRelay.buildHeader("example.com", 443)
        assertEquals(11, h[4].toInt())
        assertEquals("example.com", String(h, 5, 11, Charsets.US_ASCII))
    }

    @Test
    fun domainHeaderEncodesPortAfterName() {
        val h = Socks5UdpRelay.buildHeader("a.bc", 8080)
        val nameLen = 4
        assertEquals(((8080 ushr 8) and 0xFF).toByte(), h[5 + nameLen])
        assertEquals((8080 and 0xFF).toByte(), h[6 + nameLen])
    }

    @Test
    fun headerRoundTripsIpv4() {
        val h = Socks5UdpRelay.buildHeader("203.0.113.9", 53)
        val data = h + "payload".toByteArray()
        val parsed = Socks5UdpRelay.parseResponse(data, 0, data.size)
        assertNotNull(parsed)
        assertEquals("203.0.113.9", parsed!!.host)
        assertEquals(53, parsed.port)
        assertEquals(10, parsed.payloadOffset)
    }

    @Test
    fun headerRoundTripsIpv6() {
        val h = Socks5UdpRelay.buildHeader("2001:db8::1", 443)
        val data = h + byteArrayOf(1, 2, 3)
        val parsed = Socks5UdpRelay.parseResponse(data, 0, data.size)
        assertNotNull(parsed)
        assertEquals(22, parsed!!.payloadOffset)
        assertEquals(443, parsed.port)
    }

    @Test
    fun headerRoundTripsDomain() {
        val h = Socks5UdpRelay.buildHeader("dns.example", 853)
        val data = h + "x".toByteArray()
        val parsed = Socks5UdpRelay.parseResponse(data, 0, data.size)
        assertNotNull(parsed)
        assertEquals("dns.example", parsed!!.host)
        assertEquals(853, parsed.port)
    }

    @Test
    fun parseRejectsShortBuffer() {
        assertNull(Socks5UdpRelay.parseResponse(ByteArray(4), 0, 4))
    }

    @Test
    fun parseRejectsNonZeroFrag() {
        val h = Socks5UdpRelay.buildHeader("1.2.3.4", 53)
        h[2] = 0x01
        assertNull(Socks5UdpRelay.parseResponse(h, 0, h.size))
    }

    @Test
    fun parseRespectsOffset() {
        val h = Socks5UdpRelay.buildHeader("1.2.3.4", 53)
        val data = ByteArray(7) + h + byteArrayOf(9)
        val parsed = Socks5UdpRelay.parseResponse(data, 7, h.size + 1)
        assertNotNull(parsed)
        // payloadOffset is relative to the supplied offset
        assertEquals(10, parsed!!.payloadOffset)
        assertEquals(9.toByte(), data[7 + parsed.payloadOffset])
    }

    @Test
    fun payloadOffsetPointsAtData() {
        val h = Socks5UdpRelay.buildHeader("1.2.3.4", 53)
        val payload = "hello".toByteArray()
        val data = h + payload
        val parsed = Socks5UdpRelay.parseResponse(data, 0, data.size)!!
        assertTrue(data.copyOfRange(parsed.payloadOffset, data.size).contentEquals(payload))
    }
}
