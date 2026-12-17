package io.wlanmask.app.net

import io.wlanmask.app.Logs
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Minimal IPv4 / IPv6 header reader and writer plus checksum helpers.
 * Everything is allocation-light because it runs on the packet hot path.
 */
object Ip {

    const val PROTO_TCP = 6
    const val PROTO_UDP = 17
    const val PROTO_ICMP = 1
    const val PROTO_ICMPV6 = 58

    /** IPv4 addresses are carried as host-order ints (network byte order flipped). */
    fun u32(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    fun intToInet4(v: Int): InetAddress =
        InetAddress.getByAddress(
            byteArrayOf(
                (v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte(),
            ),
        )

    fun ipv4ToInt(a: InetAddress): Int {
        require(a is Inet4Address) { "not IPv4" }
        return u32(a.address, 0)
    }

    fun readU16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    class Parsed(
        val version: Int,
        val protocol: Int,
        val src: ByteArray,
        val dst: ByteArray,
        /** Offset of the transport segment inside the packet buffer. */
        val offset: Int,
        val length: Int,
    )

    /**
     * Parses enough of the IP header to locate the transport payload.
     * Returns null for malformed/unsupported packets (e.g. fragmented IPv4).
     */
    fun parse(buf: ByteArray, len: Int): Parsed? {
        if (len < 20) return null
        return when (buf[0].toInt() ushr 4 and 0xF) {
            4 -> parseV4(buf, len)
            6 -> parseV6(buf, len)
            else -> null
        }
    }

    private fun parseV4(buf: ByteArray, len: Int): Parsed? {
        val ihl = (buf[0].toInt() and 0x0F) * 4
        if (ihl < 20 || len < ihl) return null
        val total = readU16(buf, 2)
        if (total < ihl || total > len) {
            // Some devices hand us a longer buffer; clamp instead of dropping.
        }
        val fragField = readU16(buf, 6)
        if (fragField and 0x3FFF != 0) return null // fragmented: not supported
        val proto = buf[9].toInt() and 0xFF
        val src = byteArrayOf(buf[12], buf[13], buf[14], buf[15])
        val dst = byteArrayOf(buf[16], buf[17], buf[18], buf[19])
        val payloadLen = (if (total in ihl..len) total else len) - ihl
        return Parsed(4, proto, src, dst, ihl, payloadLen)
    }

    private fun parseV6(buf: ByteArray, len: Int): Parsed? {
        if (len < 40) return null
        val payloadLen = readU16(buf, 4)
        var next = buf[6].toInt() and 0xFF
        var off = 40
        val end = minOf(len, 40 + payloadLen)
        var guard = 0
        while (guard++ < 8) {
            when (next) {
                0, 43, 60 -> { // hop-by-hop, routing, destination options
                    if (off + 2 > end) return null
                    val n = buf[off].toInt() and 0xFF
                    off += (buf[off + 1].toInt() and 0xFF) * 8 + 8
                    next = n
                }
                44 -> { // fragment header
                    if (off + 8 > end) return null
                    if (readU16(buf, off + 2) and 0xFFF9 != 0) return null // non-first fragment
                    next = buf[off].toInt() and 0xFF
                    off += 8
                }
                51 -> { // authentication header
                    if (off + 2 > end) return null
                    next = buf[off].toInt() and 0xFF
                    off += ((buf[off + 1].toInt() and 0xFF) + 2) * 4
                }
                50 -> return null // ESP: opaque
                else -> {
                    val src = buf.copyOfRange(8, 24)
                    val dst = buf.copyOfRange(24, 40)
                    if (off >= end) return null
                    return Parsed(6, next, src, dst, off, end - off)
                }
            }
            if (off >= end) return null
        }
        return null
    }

    /** Internet checksum (RFC 1071). */
    fun checksum(data: ByteArray, offset: Int, length: Int, initial: Long = 0): Int {
        var sum = initial
        var i = offset
        var remaining = length
        while (remaining > 1) {
            sum += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
            remaining -= 2
        }
        if (remaining == 1) sum += (data[i].toInt() and 0xFF) shl 8
        while (sum ushr 16 != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    /** Pseudo-header sum for TCP/UDP over IPv4 or IPv6. */
    fun pseudoHeaderSum(version: Int, src: ByteArray, dst: ByteArray, proto: Int, length: Int): Long {
        var sum = 0L
        // IPv4 addresses are 4 bytes, IPv6 addresses are 16: both are summed in full.
        var i = 0
        while (i + 1 < src.size) {
            sum += ((src[i].toInt() and 0xFF) shl 8) or (src[i + 1].toInt() and 0xFF)
            i += 2
        }
        i = 0
        while (i + 1 < dst.size) {
            sum += ((dst[i].toInt() and 0xFF) shl 8) or (dst[i + 1].toInt() and 0xFF)
            i += 2
        }
        sum += proto.toLong()
        sum += length.toLong()
        return sum
    }

    /** Writes an IPv4 header at [out]; returns the header length (20). */
    fun writeV4Header(
        out: ByteArray,
        src: ByteArray,
        dst: ByteArray,
        proto: Int,
        payloadLen: Int,
        identification: Int,
    ): Int {
        out[0] = 0x45
        out[1] = 0
        putU16(out, 2, 20 + payloadLen)
        putU16(out, 4, identification and 0xFFFF)
        out[6] = 0x40 // Don't Fragment
        out[7] = 0
        out[8] = 64 // TTL
        out[9] = proto.toByte()
        out[10] = 0
        out[11] = 0
        System.arraycopy(src, 0, out, 12, 4)
        System.arraycopy(dst, 0, out, 16, 4)
        val c = checksum(out, 0, 20)
        out[10] = (c ushr 8).toByte()
        out[11] = c.toByte()
        return 20
    }

    fun putU16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v ushr 8).toByte()
        b[off + 1] = v.toByte()
    }

    fun putU32(b: ByteArray, off: Int, v: Int) {
        b[off] = (v ushr 24).toByte()
        b[off + 1] = (v ushr 16).toByte()
        b[off + 2] = (v ushr 8).toByte()
        b[off + 3] = v.toByte()
    }

    fun isIpv6(src: ByteArray, dst: ByteArray): Boolean = src.size == 16 || dst.size == 16

    /**
     * Synthesises an inbound IPv4/IPv6 packet carrying [payload] (TCP or UDP)
     * and writes it into the tunnel.
     */
    fun emit(
        link: PacketSink,
        versionHint: Int,
        src: ByteArray,
        dst: ByteArray,
        proto: Int,
        payload: ByteArray,
        payloadLen: Int,
        identification: () -> Int,
    ) {
        if (src.size == 4 && dst.size == 4) {
            val total = 20 + payloadLen
            val out = ByteArray(total)
            writeV4Header(out, src, dst, proto, payloadLen, identification())
            System.arraycopy(payload, 0, out, 20, payloadLen)
            link.send(out, total)
        } else {
            if (src.size != 16 || dst.size != 16) {
                io.wlanmask.app.Logs.w("Ip", "address-family mismatch src=${src.size} dst=${dst.size}")
                return
            }
            val total = 40 + payloadLen
            val out = ByteArray(total)
            out[0] = 0x60
            out[1] = 0
            out[2] = 0
            out[3] = 0
            putU16(out, 4, payloadLen)
            out[6] = proto.toByte()
            out[7] = 64
            System.arraycopy(src, 0, out, 8, 16)
            System.arraycopy(dst, 0, out, 24, 16)
            System.arraycopy(payload, 0, out, 40, payloadLen)
            link.send(out, total)
        }
    }

    fun inetBytes(addr: String, v6: Boolean): ByteArray? = try {
        val a = InetAddress.getByName(addr)
        if (a is Inet6Address && !v6) null else a.address
    } catch (t: Throwable) {
        Logs.w("Ip", "bad address $addr")
        null
    }
}

/** Destination for synthesised packets. */
fun interface PacketSink {
    fun send(buf: ByteArray, len: Int)
}
