package io.wlanmask.app.net

/** Parsed TCP segment. Sequence/ack numbers are unsigned 32-bit values held in Int. */
class TcpSegment(
    val srcPort: Int,
    val dstPort: Int,
    val seq: Int,
    val ack: Int,
    val dataOffsetBytes: Int,
    val flags: Int,
    val window: Int,
    val payloadOffset: Int,
    val payloadLength: Int,
    /** Window scale advertised by the sender, if the SYN carried one. */
    val windowScale: Int?,
) {
    val fin: Boolean get() = flags and Tcp.FIN != 0
    val syn: Boolean get() = flags and Tcp.SYN != 0
    val rst: Boolean get() = flags and Tcp.RST != 0
    val psh: Boolean get() = flags and Tcp.PSH != 0
    val ackFlag: Boolean get() = flags and Tcp.ACK != 0
}

object Tcp {
    const val FIN = 0x01
    const val SYN = 0x02
    const val RST = 0x04
    const val PSH = 0x08
    const val ACK = 0x10
    const val URG = 0x20

    const val OPT_END = 0
    const val OPT_NOP = 1
    const val OPT_MSS = 2
    const val OPT_WSCALE = 3
    const val OPT_SACK_PERM = 4
    const val OPT_TIMESTAMPS = 8

    /** Sequence-space comparison (RFC 1982) for unsigned 32-bit counters. */
    fun lt(a: Int, b: Int): Boolean = (a - b) < 0
    fun le(a: Int, b: Int): Boolean = (a - b) <= 0
    fun gt(a: Int, b: Int): Boolean = (a - b) > 0
    fun ge(a: Int, b: Int): Boolean = (a - b) >= 0

    fun parse(buf: ByteArray, off: Int, len: Int): TcpSegment? {
        if (len < 20) return null
        val srcPort = Ip.readU16(buf, off)
        val dstPort = Ip.readU16(buf, off + 2)
        val seq = ((buf[off + 4].toInt() and 0xFF) shl 24) or ((buf[off + 5].toInt() and 0xFF) shl 16) or
            ((buf[off + 6].toInt() and 0xFF) shl 8) or (buf[off + 7].toInt() and 0xFF)
        val ack = ((buf[off + 8].toInt() and 0xFF) shl 24) or ((buf[off + 9].toInt() and 0xFF) shl 16) or
            ((buf[off + 10].toInt() and 0xFF) shl 8) or (buf[off + 11].toInt() and 0xFF)
        val dataOffset = ((buf[off + 12].toInt() and 0xF0) ushr 4) * 4
        if (dataOffset < 20 || dataOffset > len) return null
        val flags = buf[off + 13].toInt() and 0x3F
        val window = Ip.readU16(buf, off + 14)

        var scale: Int? = null
        var i = off + 20
        val optEnd = off + dataOffset
        while (i < optEnd) {
            when (val kind = buf[i].toInt() and 0xFF) {
                OPT_END -> break
                OPT_NOP -> i++
                else -> {
                    if (i + 1 >= optEnd) break
                    val ol = buf[i + 1].toInt() and 0xFF
                    if (ol < 2 || i + ol > optEnd) break
                    if (kind == OPT_WSCALE && ol == 3) scale = buf[i + 2].toInt() and 0xFF
                    if (kind == OPT_MSS && ol == 4) {
                        // MSS is respected implicitly by our MTU-driven segmentation.
                    }
                    i += ol
                }
            }
        }

        return TcpSegment(
            srcPort = srcPort,
            dstPort = dstPort,
            seq = seq,
            ack = ack,
            dataOffsetBytes = dataOffset,
            flags = flags,
            window = window,
            payloadOffset = off + dataOffset,
            payloadLength = len - dataOffset,
            windowScale = scale,
        )
    }

    data class Options(
        val mss: Int = 0,
        val windowScale: Int = 0,
        val sackPermitted: Boolean = false,
    )

    /** Serialises a TCP segment (with options) into [out] and returns its length. */
    fun write(
        out: ByteArray,
        outOffset: Int,
        srcPort: Int,
        dstPort: Int,
        seq: Int,
        ack: Int,
        flags: Int,
        window: Int,
        payload: ByteArray?,
        payloadOffset: Int,
        payloadLength: Int,
        options: Options?,
    ): Int {
        var optLen = 0
        if (options != null && (flags and SYN) != 0) {
            // MSS(4) + SACK_PERM(2) + NOP(1) + WSCALE(3) = 10 bytes
            optLen = 10
        }
        val hdr = 20 + optLen
        val tcpLen = hdr + payloadLength
        Ip.putU16(out, outOffset, srcPort)
        Ip.putU16(out, outOffset + 2, dstPort)
        Ip.putU32(out, outOffset + 4, seq)
        Ip.putU32(out, outOffset + 8, ack)
        out[outOffset + 12] = (((hdr / 4) shl 4) and 0xF0).toByte()
        out[outOffset + 13] = (flags and 0x3F).toByte()
        Ip.putU16(out, outOffset + 14, window)
        out[outOffset + 16] = 0
        out[outOffset + 17] = 0
        out[outOffset + 18] = 0
        out[outOffset + 19] = 0
        if (optLen > 0 && options != null) {
            var p = outOffset + 20
            out[p++] = OPT_MSS.toByte()
            out[p++] = 4
            Ip.putU16(out, p, options.mss)
            p += 2
            if (options.sackPermitted) {
                out[p++] = OPT_SACK_PERM.toByte()
                out[p++] = 2
            } else {
                out[p++] = OPT_NOP.toByte()
                out[p++] = OPT_NOP.toByte()
            }
            out[p++] = OPT_WSCALE.toByte()
            out[p++] = 3
            out[p++] = options.windowScale.toByte()
        }
        if (payloadLength > 0 && payload != null) {
            System.arraycopy(payload, payloadOffset, out, outOffset + hdr, payloadLength)
        }
        return tcpLen
    }

    fun writeSegment(
        link: PacketSink,
        version: Int,
        src: ByteArray,
        dst: ByteArray,
        srcPort: Int,
        dstPort: Int,
        seq: Int,
        ack: Int,
        flags: Int,
        window: Int,
        payload: ByteArray?,
        payloadOffset: Int,
        payloadLength: Int,
        options: Options? = null,
        identification: () -> Int,
    ) {
        val hdrLen = 20 + if (options != null && (flags and SYN) != 0) 10 else 0
        val seg = ByteArray(hdrLen + payloadLength)
        val len = write(seg, 0, srcPort, dstPort, seq, ack, flags, window, payload, payloadOffset, payloadLength, options)
        val pseudo = if (src.size == 4) {
            Ip.pseudoHeaderSum(4, src, dst, Ip.PROTO_TCP, len)
        } else {
            Ip.pseudoHeaderSum(6, src, dst, Ip.PROTO_TCP, len)
        }
        val c = Ip.checksum(seg, 0, len, pseudo)
        seg[16] = (c ushr 8).toByte()
        seg[17] = c.toByte()
        Ip.emit(link, version, src, dst, Ip.PROTO_TCP, seg, len, identification)
    }
}
