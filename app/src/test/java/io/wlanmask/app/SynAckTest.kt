package io.wlanmask.app

import io.wlanmask.app.net.Ip
import io.wlanmask.app.net.PacketSink
import io.wlanmask.app.net.Tcp
import org.junit.Assert.assertEquals
import org.junit.Test

/** Byte-level verification of the synthetic SYN-ACK that the userspace stack emits. */
class SynAckTest {

    @Test
    fun synAckChecksumsAreValid() {
        var captured: ByteArray? = null
        val sink = PacketSink { buf, len -> captured = buf.copyOf(len) }

        Tcp.writeSegment(
            link = sink,
            version = 4,
            src = byteArrayOf(172.toByte(), 66, 147.toByte(), 243.toByte()),
            dst = byteArrayOf(10, 7, 0, 1),
            srcPort = 443,
            dstPort = 12345,
            seq = -1361054925,
            ack = -2081818962,
            flags = Tcp.SYN or Tcp.ACK,
            window = 65535,
            payload = null,
            payloadOffset = 0,
            payloadLength = 0,
            options = Tcp.Options(mss = 1340, windowScale = 0, sackPermitted = false),
        ) { 7 }

        val pkt = captured!!
        assertEquals("header 20 + options 10", 50, pkt.size)

        // IPv4 header checksum must verify.
        val ipSum = Ip.checksum(pkt, 0, 20)
        assertEquals("ip checksum", 0, ipSum)
        assertEquals(0x45, pkt[0].toInt() and 0xFF)
        assertEquals(Ip.PROTO_TCP, pkt[9].toInt())

        // TCP checksum with the pseudo header must verify.
        val segLen = pkt.size - 20
        val pseudo = Ip.pseudoHeaderSum(
            4,
            byteArrayOf(172.toByte(), 66, 147.toByte(), 243.toByte()),
            byteArrayOf(10, 7, 0, 1),
            Ip.PROTO_TCP,
            segLen,
        )
        val tcpSum = Ip.checksum(pkt, 20, segLen, pseudo)
        assertEquals("tcp checksum", 0, tcpSum)

        // Sanity: ports, data offset, flags.
        assertEquals(443, Ip.readU16(pkt, 20))
        assertEquals(12345, Ip.readU16(pkt, 22))
        assertEquals(7, ((pkt[32].toInt() and 0xF0) ushr 4))
        val flags = pkt[33].toInt() and 0x3F
        assertEquals(Tcp.SYN or Tcp.ACK, flags)
    }
}
