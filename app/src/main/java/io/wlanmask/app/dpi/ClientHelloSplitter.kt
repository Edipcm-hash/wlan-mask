package io.wlanmask.app.dpi

import io.wlanmask.app.config.SplitMode
import java.util.concurrent.ThreadLocalRandom

/**
 * Splits an outbound TLS ClientHello into several TCP segments so that
 * stateless (and many stateful) DPI engines cannot see the SNI in a single
 * packet. The byte stream itself is never modified: only its TCP framing.
 *
 * The returned list contains byte ranges of the original buffer, in order.
 */
object ClientHelloSplitter {

    data class Range(val offset: Int, val length: Int)

    private data class Sni(val start: Int, val end: Int)

    /**
     * Locates the first hostname inside a TLS ClientHello.
     * Returns absolute offsets inside [buf] or null when the buffer is not (yet)
     * a complete ClientHello with an SNI extension.
     */
    fun findSni(buf: ByteArray, len: Int): Pair<Int, Int>? {
        val s = parseSni(buf, len) ?: return null
        return s.start to s.end
    }

    fun isClientHello(buf: ByteArray, len: Int): Boolean {
        if (len < 6) return false
        if (buf[0].toInt() and 0xFF != 0x16) return false // handshake record
        // A ClientHello record must at least announce its length.
        val recLen = ((buf[3].toInt() and 0xFF) shl 8) or (buf[4].toInt() and 0xFF)
        if (recLen < 38 || recLen > 16384) return false
        return buf[5].toInt() and 0xFF == 0x01
    }

    private fun parseSni(buf: ByteArray, len: Int): Sni? {
        if (len < 43) return null
        if (!isClientHello(buf, len)) return null

        val hsLen = ((buf[6].toInt() and 0xFF) shl 16) or ((buf[7].toInt() and 0xFF) shl 8) or (buf[8].toInt() and 0xFF)
        if (hsLen < 38) return null
        val hsEnd = minOf(len, 9 + hsLen)
        var p = 9
        if (p + 2 + 32 > hsEnd) return null
        p += 2 // legacy_version
        p += 32 // random
        if (p + 1 > hsEnd) return null
        val sessionIdLen = buf[p].toInt() and 0xFF
        p += 1 + sessionIdLen
        if (p + 2 > hsEnd) return null
        val cipherLen = readU16(buf, p)
        p += 2 + cipherLen
        if (p + 1 > hsEnd) return null
        val compLen = buf[p].toInt() and 0xFF
        p += 1 + compLen
        if (p + 2 > hsEnd) return null
        val extLen = readU16(buf, p)
        p += 2
        val extEnd = minOf(hsEnd, p + extLen)

        while (p + 4 <= extEnd) {
            val type = readU16(buf, p)
            val eLen = readU16(buf, p + 2)
            val data = p + 4
            if (data + eLen > extEnd) return null
            if (type == 0x0000) { // server_name
                if (eLen < 5) return null
                val listLen = readU16(buf, data)
                var q = data + 2
                val listEnd = minOf(data + 2 + listLen, data + eLen)
                while (q + 3 <= listEnd) {
                    val nameType = buf[q].toInt() and 0xFF
                    val nameLen = readU16(buf, q + 1)
                    val nameStart = q + 3
                    if (nameStart + nameLen > listEnd) return null
                    if (nameType == 0 && nameLen > 0) return Sni(nameStart, nameStart + nameLen)
                    q = nameStart + nameLen
                }
                return null
            }
            p = data + eLen
        }
        return null
    }

    private fun readU16(b: ByteArray, o: Int): Int = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    /**
     * Computes the segment boundaries for [len] bytes of an outbound buffer.
     * Returns a single full range when splitting is disabled or not applicable.
     */
    fun plan(
        buf: ByteArray,
        len: Int,
        enabled: Boolean,
        mode: SplitMode,
        fragmentSize: Int,
        sniObfuscate: Boolean,
    ): List<Range> {
        if (!enabled || len < 12) return listOf(Range(0, len))
        if (!isClientHello(buf, len)) return listOf(Range(0, len))

        val sni = parseSni(buf, len)
        val cuts = ArrayList<Int>(6)

        when (mode) {
            SplitMode.SNI -> {
                if (sni != null) {
                    // Optional extra obfuscation: keep the very first character alone,
                    // then break again inside the hostname.
                    if (sniObfuscate && sni.end - sni.start > 2) cuts.add(sni.start + 1)
                    cuts.add(minOf(sni.start + 2, sni.end))
                } else {
                    cuts.add(5)
                }
            }
            SplitMode.RECORD -> {
                cuts.add(5)
                if (sni != null && sniObfuscate) cuts.add(sni.start + 1)
            }
            SplitMode.FIXED -> {
                val n = fragmentSize.coerceIn(1, 64)
                cuts.add(n)
                if (len > n * 3) cuts.add(n * 2)
            }
            SplitMode.RANDOM -> {
                val rnd = ThreadLocalRandom.current()
                var p = 1
                var count = 0
                while (p < len && count < 5) {
                    val chunk = rnd.nextInt(1, 8)
                    p += chunk
                    if (p < len) cuts.add(p)
                    count++
                }
            }
        }

        cuts.removeIf { it <= 0 || it >= len }
        cuts.sort()
        val distinct = cuts.distinct()
        if (distinct.isEmpty()) return listOf(Range(0, len))

        val ranges = ArrayList<Range>(distinct.size + 1)
        var prev = 0
        for (c in distinct) {
            ranges.add(Range(prev, c - prev))
            prev = c
        }
        ranges.add(Range(prev, len - prev))
        return ranges
    }

    /** Human readable hostname for UI/logging. */
    fun peekHost(buf: ByteArray, len: Int): String? {
        val s = parseSni(buf, len) ?: return null
        return String(buf, s.start, s.end - s.start, Charsets.US_ASCII)
    }
}
