package io.wlanmask.app.dns

import io.wlanmask.app.Logs
import java.util.concurrent.ConcurrentHashMap

/** Parsed view over a DNS message (query or response). */
object DnsWire {

    class Question(val name: String, val type: Int, val cls: Int)

    class Parsed(
        val id: Int,
        val isResponse: Boolean,
        val questions: List<Question>,
        val rcode: Int,
        val answers: List<Answer>,
    )

    class Answer(val name: String, val type: Int, val ttl: Long, val data: ByteArray)

    fun parse(msg: ByteArray): Parsed? {
        if (msg.size < 12) return null
        val id = u16(msg, 0)
        val flags = u16(msg, 2)
        val qd = u16(msg, 4)
        val an = u16(msg, 6)
        var p = 12
        val questions = ArrayList<Question>(qd)
        repeat(qd) {
            val name = readName(msg, p) ?: return null
            p = name.second
            if (p + 4 > msg.size) return null
            questions.add(Question(name.first, u16(msg, p), u16(msg, p + 2)))
            p += 4
        }
        val answers = ArrayList<Answer>(an)
        repeat(an) {
            val name = readName(msg, p) ?: return null
            p = name.second
            if (p + 10 > msg.size) return null
            val type = u16(msg, p)
            val ttl = ((msg[p + 4].toLong() and 0xFF) shl 24) or ((msg[p + 5].toLong() and 0xFF) shl 16) or
                ((msg[p + 6].toLong() and 0xFF) shl 8) or (msg[p + 7].toLong() and 0xFF)
            val rdLen = u16(msg, p + 8)
            p += 10
            if (p + rdLen > msg.size) return null
            answers.add(Answer(name.first, type, ttl, msg.copyOfRange(p, p + rdLen)))
            p += rdLen
        }
        return Parsed(id, flags and 0x8000 != 0, questions, flags and 0x000F, answers)
    }

    fun firstQuestionKey(msg: ByteArray): String? {
        val p = parse(msg) ?: return null
        val q = p.questions.firstOrNull() ?: return null
        return q.type.toString() + "|" + q.name.lowercase()
    }

    /**
     * Returns a copy of [reply] carrying the transaction ID of [query]. Needed when a
     * cached response is reused: DNS clients match replies to queries by this ID.
     */
    fun withId(reply: ByteArray, query: ByteArray): ByteArray {
        if (reply.size < 2 || query.size < 2) return reply
        val copy = reply.copyOf()
        copy[0] = query[0]
        copy[1] = query[1]
        return copy
    }

    /** Minimum TTL across answers, clamped to [0, 3600]. */
    fun minTtl(msg: ByteArray): Int {
        val p = parse(msg) ?: return 60
        if (p.answers.isEmpty()) return 30
        val min = p.answers.minOf { it.ttl }
        return min.coerceIn(0, 3600).toInt().coerceAtLeast(10)
    }

    /** Splits an EDNS(0) OPT record off the additional section so the question can be re-encoded. */
    fun questionsOnly(query: ByteArray): ByteArray? {
        val p = parse(query) ?: return null
        if (p.questions.isEmpty() || p.questions.size > 4) return null
        val out = java.io.ByteArrayOutputStream(64)
        val id = ByteArray(2)
        id[0] = query[0]
        id[1] = query[1]
        out.write(id)
        out.write(byteArrayOf(0x01, 0x00)) // RD=1
        out.write(byteArrayOf(0x00, p.questions.size.toByte()))
        out.write(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        for (q in p.questions) {
            for (label in q.name.split('.')) {
                if (label.isEmpty()) continue
                val b = label.toByteArray(Charsets.US_ASCII)
                if (b.size > 63) return null
                out.write(b.size)
                out.write(b)
            }
            out.write(0)
            out.write(byteArrayOf((q.type ushr 8).toByte(), q.type.toByte(), 0x00, 0x01))
        }
        return out.toByteArray()
    }

    private fun readName(msg: ByteArray, start: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var p = start
        var jumped = false
        var end = start
        var guard = 0
        while (guard++ < 64) {
            if (p >= msg.size) return null
            val len = msg[p].toInt() and 0xFF
            when {
                len == 0 -> {
                    if (!jumped) end = p + 1
                    return sb.toString() to end
                }
                len and 0xC0 == 0xC0 -> {
                    if (p + 1 >= msg.size) return null
                    val ptr = ((len and 0x3F) shl 8) or (msg[p + 1].toInt() and 0xFF)
                    if (!jumped) end = p + 2
                    jumped = true
                    p = ptr
                }
                else -> {
                    if (p + 1 + len > msg.size) return null
                    if (sb.isNotEmpty()) sb.append('.')
                    sb.append(String(msg, p + 1, len, Charsets.US_ASCII))
                    p += 1 + len
                }
            }
        }
        return null
    }

    fun u16(b: ByteArray, o: Int): Int = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    /**
     * Builds a minimal NXDOMAIN answer for [query]. Used by the blocklist so the
     * client fails fast instead of waiting for a timeout.
     */
    fun nxDomain(query: ByteArray): ByteArray {
        val parsed = parse(query)
        val out = java.io.ByteArrayOutputStream(64)
        val header = ByteArray(12)
        header[0] = query.getOrElse(0) { 0 }
        header[1] = query.getOrElse(1) { 0 }
        header[2] = 0x81.toByte() // QR=1 opcode=0 AA=0 TC=0 RD=1
        header[3] = 0x83.toByte() // RA=1 Z=0 rcode=3 (NXDOMAIN)
        val qd = parsed?.questions?.size ?: 0
        header[4] = ((qd ushr 8) and 0xFF).toByte()
        header[5] = (qd and 0xFF).toByte()
        out.write(header)
        parsed?.questions?.forEach { q ->
            encodeName(out, q.name)
            out.write(
                byteArrayOf(
                    (q.type ushr 8).toByte(), q.type.toByte(),
                    (q.cls ushr 8).toByte(), q.cls.toByte(),
                ),
            )
        }
        return out.toByteArray()
    }

    /**
     * Rebuilds a DNS response without its AAAA answers. Android prefers IPv6 when a
     * AAAA record exists; on IPv4-only networks that produces long stalls. Dropping
     * AAAA (only when IPv4 answers exist) keeps direct mode fast.
     */
    fun stripAaaa(msg: ByteArray): ByteArray? {
        val parsed = parse(msg) ?: return null
        if (parsed.answers.none { it.type == 28 }) return msg
        if (parsed.answers.none { it.type == 1 }) return msg
        // Re-encode from parsed data. Name compression is dropped, which is always legal.
        val out = java.io.ByteArrayOutputStream(msg.size)
        val header = msg.copyOfRange(0, 12)
        val kept = parsed.answers.filter { it.type != 28 }
        header[6] = ((kept.size ushr 8) and 0xFF).toByte()
        header[7] = (kept.size and 0xFF).toByte()
        header[10] = 0
        header[11] = 0
        out.write(header)
        for (q in parsed.questions) {
            encodeName(out, q.name)
            out.write(byteArrayOf((q.type ushr 8).toByte(), q.type.toByte(), 0x00, 0x01))
        }
        for (a in kept) {
            encodeName(out, a.name)
            out.write(byteArrayOf((a.type ushr 8).toByte(), a.type.toByte(), 0x00, 0x01))
            val ttl = a.ttl.coerceIn(0, 0xFFFFFF)
            out.write(
                byteArrayOf(
                    (ttl ushr 24).toByte(), (ttl ushr 16).toByte(), (ttl ushr 8).toByte(), ttl.toByte(),
                    (a.data.size ushr 8).toByte(), a.data.size.toByte(),
                ),
            )
            out.write(a.data)
        }
        return out.toByteArray()
    }

    private fun encodeName(out: java.io.ByteArrayOutputStream, name: String) {
        for (label in name.split('.')) {
            if (label.isEmpty()) continue
            val b = label.toByteArray(Charsets.US_ASCII)
            if (b.size > 63) return
            out.write(b.size)
            out.write(b)
        }
        out.write(0)
    }
}

/** Maps resolved IPs back to hostnames so proxied connections can use remote DNS. */
class DomainTable {
    private class Entry(val host: String, val expiresAt: Long)

    private val map = ConcurrentHashMap<String, Entry>()
    private val lastSweep = java.util.concurrent.atomic.AtomicLong(0)

    fun remember(ip: String, host: String, ttlSec: Int) {
        if (host.isEmpty() || host.any { !(it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') }) return
        map[ip] = Entry(host, System.currentTimeMillis() + ttlSec.coerceIn(10, 3600) * 1000L)
        sweep()
    }

    fun lookup(ip: String): String? {
        val e = map[ip] ?: return null
        if (e.expiresAt < System.currentTimeMillis()) {
            map.remove(ip)
            return null
        }
        return e.host
    }

    private fun sweep() {
        val now = System.currentTimeMillis()
        val last = lastSweep.get()
        if (now - last < 30_000) return
        if (!lastSweep.compareAndSet(last, now)) return
        map.entries.removeIf { it.value.expiresAt < now }
    }
}
