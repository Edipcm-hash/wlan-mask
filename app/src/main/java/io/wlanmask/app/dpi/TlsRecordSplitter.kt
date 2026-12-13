package io.wlanmask.app.dpi

import java.util.concurrent.ThreadLocalRandom

/**
 * TLS record aware splitting and statistical traffic masking.
 *
 * Two independent protections:
 *  - [planRecords] re-frames a TLS stream at record boundaries and sends the records in
 *    separate TCP segments, so TLS 1.3 encrypted records never travel in one packet.
 *  - [maskedRanges] randomises segment sizes (and the caller randomises timing) so packet
 *    lengths and the gaps between them do not form a recognisable fingerprint.
 */
object TlsRecordSplitter {

    data class Record(val offset: Int, val length: Int, val type: Int, val complete: Boolean)

    private const val TYPE_CHANGE_CIPHER_SPEC = 20
    private const val TYPE_ALERT = 21
    private const val TYPE_HANDSHAKE = 22
    private const val TYPE_APP_DATA = 23

    /** Parses complete TLS records in [buf]; stops at the first partial record. */
    fun parseRecords(buf: ByteArray, len: Int): List<Record> {
        val out = ArrayList<Record>(8)
        var p = 0
        while (p + 5 <= len) {
            val type = buf[p].toInt() and 0xFF
            if (type !in TYPE_CHANGE_CIPHER_SPEC..TYPE_APP_DATA) break
            val major = buf[p + 1].toInt() and 0xFF
            val recLen = ((buf[p + 3].toInt() and 0xFF) shl 8) or (buf[p + 4].toInt() and 0xFF)
            if (major != 3 || recLen > 16384 + 2048) break
            val total = 5 + recLen
            if (p + total > len) {
                out.add(Record(p, len - p, type, complete = false))
                break
            }
            out.add(Record(p, total, type, complete = true))
            p += total
        }
        return out
    }

    fun isTlsStream(buf: ByteArray, len: Int): Boolean {
        if (len < 5) return false
        val type = buf[0].toInt() and 0xFF
        val major = buf[1].toInt() and 0xFF
        return type in TYPE_CHANGE_CIPHER_SPEC..TYPE_APP_DATA && major == 3
    }

    /**
     * Splits a TLS stream into record-sized ranges. Returns null when the buffer is not a
     * TLS stream or only holds one record (nothing to gain).
     */
    fun planRecords(buf: ByteArray, len: Int, enabled: Boolean): List<Int>? {
        if (!enabled || len < 32) return null
        if (!isTlsStream(buf, len)) return null
        val records = parseRecords(buf, len)
        if (records.size < 2) return null
        val cuts = ArrayList<Int>(records.size)
        var p = 0
        for (r in records) {
            if (!r.complete) break
            p += r.length
            if (p < len) cuts.add(p)
        }
        return cuts.distinct().filter { it in 1 until len }
    }

    /**
     * Randomised segment boundaries for masking. With level 1 the first two segments are
     * nudged by ±3 bytes; with level 2 every segment gets a random size in 90–120 % of the
     * requested MSS.
     */
    fun maskedRanges(len: Int, mss: Int, level: Int, enabled: Boolean): List<Pair<Int, Int>> {
        if (!enabled || level <= 0 || len <= 0) return listOf(0 to len)
        val rnd = ThreadLocalRandom.current()
        val out = ArrayList<Pair<Int, Int>>()
        var off = 0
        var index = 0
        while (off < len) {
            val base = if (level >= 2) mss else mss
            val jitter = if (level >= 2) rnd.nextInt(-mss / 6, mss / 6) else rnd.nextInt(-3, 4)
            val planned = (base + jitter).coerceIn(64, mss)
            val n = minOf(planned, len - off)
            // level 1 only jitters the first two segments, then returns to plain MSS
            if (level == 1 && index >= 2) {
                val rest = len - off
                out.add(off to rest)
                break
            }
            out.add(off to n)
            off += n
            index++
        }
        return if (out.isEmpty()) listOf(0 to len) else out
    }

    /** Extra delay between masked segments, in milliseconds. */
    fun maskingDelayMs(level: Int, enabled: Boolean): Long {
        if (!enabled || level <= 0) return 0
        return if (level >= 2) ThreadLocalRandom.current().nextLong(2, 9) else ThreadLocalRandom.current().nextLong(0, 3)
    }
}
