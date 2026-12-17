package io.wlanmask.app

import io.wlanmask.app.net.Ip
import io.wlanmask.app.net.Tcp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketTest {

    @Test
    fun ipv4ChecksumMatchesRfcExample() {
        // Classic header from RFC 791 / Wikipedia checksum example.
        val hdr = byteArrayOf(
            0x45, 0x00, 0x00, 0x3c, 0x1c, 0x46, 0x40, 0x00, 0x40, 0x06,
            0x00, 0x00, 0xac.toByte(), 0x10, 0x0a, 0x63, 0xac.toByte(), 0x10, 0x0a, 0x0c,
        )
        val c = Ip.checksum(hdr, 0, hdr.size)
        assertEquals(0xb1e6, c)
    }

    @Test
    fun parsesIpv4TcpPacket() {
        val seg = ByteArray(20)
        Ip.putU16(seg, 0, 54321)
        Ip.putU16(seg, 2, 443)
        Ip.putU32(seg, 4, 0x12345678)
        Ip.putU32(seg, 8, 0x0)
        seg[12] = 0x50
        seg[13] = Tcp.SYN.toByte()
        Ip.putU16(seg, 14, 65535)

        val pkt = ByteArray(40)
        Ip.writeV4Header(pkt, byteArrayOf(10, 0, 0, 2), byteArrayOf(1, 1, 1, 1), Ip.PROTO_TCP, 20, 7)
        System.arraycopy(seg, 0, pkt, 20, 20)

        val parsed = Ip.parse(pkt, pkt.size)
        assertNotNull(parsed)
        assertEquals(4, parsed!!.version)
        assertEquals(Ip.PROTO_TCP, parsed.protocol)
        assertEquals(20, parsed.offset)

        val tcp = Tcp.parse(pkt, parsed.offset, parsed.length)
        assertNotNull(tcp)
        assertEquals(54321, tcp!!.srcPort)
        assertEquals(443, tcp.dstPort)
        assertEquals(0x12345678, tcp.seq)
        assertTrue(tcp.syn)
        assertTrue(!tcp.ackFlag)
        assertEquals(65535, tcp.window)
        assertNull(tcp.windowScale)
    }

    @Test
    fun parsesWindowScaleOption() {
        val seg = ByteArray(32)
        Ip.putU16(seg, 0, 1234)
        Ip.putU16(seg, 2, 80)
        seg[12] = 0x80.toByte() // data offset 8 words = 32 bytes
        seg[13] = Tcp.SYN.toByte()
        // MSS
        seg[20] = 2; seg[21] = 4; Ip.putU16(seg, 22, 1460)
        // NOP, NOP, WSCALE 14
        seg[24] = 1; seg[25] = 3; seg[26] = 3; seg[27] = 14
        // Padding
        seg[28] = 1; seg[29] = 1; seg[30] = 1; seg[31] = 1

        val tcp = Tcp.parse(seg, 0, seg.size)
        assertNotNull(tcp)
        assertEquals(14, tcp!!.windowScale)
    }

    @Test
    fun ignoresIpv4Fragments() {
        val pkt = ByteArray(40)
        Ip.writeV4Header(pkt, byteArrayOf(10, 0, 0, 2), byteArrayOf(1, 1, 1, 1), Ip.PROTO_TCP, 20, 7)
        Ip.putU16(pkt, 6, 0x2000 or 5) // more fragments + offset 5
        assertNull(Ip.parse(pkt, pkt.size))
    }

    @Test
    fun parsesIpv6Tcp() {
        val seg = ByteArray(20)
        Ip.putU16(seg, 0, 50000)
        Ip.putU16(seg, 2, 443)
        seg[12] = 0x50
        seg[13] = Tcp.ACK.toByte()
        val pkt = ByteArray(60)
        pkt[0] = 0x60
        Ip.putU16(pkt, 4, 20)
        pkt[6] = Ip.PROTO_TCP.toByte()
        System.arraycopy(ByteArray(16) { 0x11 }, 0, pkt, 8, 16)
        System.arraycopy(ByteArray(16) { 0x22 }, 0, pkt, 24, 16)
        System.arraycopy(seg, 0, pkt, 40, 20)

        val parsed = Ip.parse(pkt, pkt.size)
        assertNotNull(parsed)
        assertEquals(6, parsed!!.version)
        assertEquals(40, parsed.offset)
        val tcp = Tcp.parse(pkt, parsed.offset, parsed.length)
        assertEquals(443, tcp!!.dstPort)
        assertTrue(tcp.ackFlag)
    }

    @Test
    fun sequenceArithmeticWraps() {
        assertTrue(Tcp.lt(Int.MAX_VALUE, Int.MIN_VALUE)) // 0x7fffffff < 0x80000000 unsigned
        assertTrue(Tcp.gt(0, -1)) // 0 > 0xffffffff unsigned
        assertTrue(Tcp.le(-1, 0))
    }

    @Test
    fun writtenTcpChecksumIsValid() {
        val payload = "hello".toByteArray()
        var captured: ByteArray? = null
        val sink = io.wlanmask.app.net.PacketSink { buf, len -> captured = buf.copyOf(len) }
        Tcp.writeSegment(
            sink, 4, byteArrayOf(10, 0, 0, 1), byteArrayOf(93, 184.toByte(), 216.toByte(), 34),
            12345, 443, 1000, 2000, Tcp.ACK or Tcp.PSH, 65535, payload, 0, payload.size, null,
        ) { 1 }
        val pkt = captured!!
        val parsed = Ip.parse(pkt, pkt.size)!!
        val segOff = parsed.offset
        val segLen = pkt.size - segOff
        // Compute the checksum with the checksum field zeroed; result must be 0.
        val copy = pkt.copyOfRange(segOff, pkt.size)
        val pseudo = Ip.pseudoHeaderSum(4, byteArrayOf(10, 0, 0, 1), byteArrayOf(93, 184.toByte(), 216.toByte(), 34), Ip.PROTO_TCP, segLen)
        val c = Ip.checksum(copy, 0, segLen, pseudo)
        assertEquals(0, c)
        assertEquals(5, pkt.size - segOff - 20)
    }

    @Test
    fun ipv6TcpChecksumCoversFullAddress() {
        val payload = "hello ipv6".toByteArray()
        var captured: ByteArray? = null
        val sink = io.wlanmask.app.net.PacketSink { buf, len -> captured = buf.copyOf(len) }
        val src = byteArrayOf(0x20, 0x01, 0x0d, 0xb8.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1)
        val dst = byteArrayOf(0x20, 0x01, 0x0d, 0xb8.toByte(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2)
        Tcp.writeSegment(
            sink, 6, src, dst, 12345, 443, 1000, 2000, Tcp.ACK or Tcp.PSH, 65535, payload, 0, payload.size, null,
        ) { 1 }
        val pkt = captured!!
        // IPv6 header is 40 bytes, TCP segment follows.
        assertEquals(40 + 20 + payload.size, pkt.size)
        val segLen = pkt.size - 40
        var pseudo = 0L
        var i = 0
        while (i < 16) {
            pseudo += ((src[i].toInt() and 0xFF) shl 8) or (src[i + 1].toInt() and 0xFF)
            pseudo += ((dst[i].toInt() and 0xFF) shl 8) or (dst[i + 1].toInt() and 0xFF)
            i += 2
        }
        pseudo += Ip.PROTO_TCP.toLong() + segLen.toLong()
        val c = Ip.checksum(pkt, 40, segLen, pseudo)
        assertEquals("IPv6 TCP checksum must cover the whole 128-bit addresses", 0, c)
    }
}
