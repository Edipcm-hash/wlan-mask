package io.wlanmask.app.diagnostics

import io.wlanmask.app.net.Ip
import io.wlanmask.app.net.Tcp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Bounded ring of the last N packets seen by the tunnel, decoded enough to tell whether
 * replies are being produced and what the kernel should accept. Attached to the
 * diagnostic report when the user reports "connected but no internet".
 */
object PacketTrace {
    private const val CAPACITY = 160

    data class Entry(
        val time: Long,
        val dir: Char, // '>' outbound from app, '<' inbound to app
        val version: Int,
        val proto: Int,
        val src: String,
        val sport: Int,
        val dst: String,
        val dport: Int,
        val flags: Int,
        val len: Int,
        val seq: Long,
        val ack: Long,
    )

    private val ring = ArrayDeque<Entry>(CAPACITY)
    private val bulkCounter = AtomicLong(0)
    @Volatile var enabled: Boolean = true

    /**
     * Data and pure-ACK packets are sampled 1:16; SYN/FIN/RST handshakes and DNS are
     * always kept. Formatting every packet on a gigabit-class flow was pure overhead on
     * the tunnel reader thread. Returns true once every 16 calls.
     */
    fun acceptBulk(): Boolean = (bulkCounter.incrementAndGet() and 15L) == 0L

    fun recordOutbound(buf: ByteArray, len: Int, parsed: Ip.Parsed, seg: TcpSegmentLike?) {
        if (!enabled) return
        add(
            '>', parsed.version, parsed.protocol,
            host(parsed.src), seg?.srcPort ?: 0,
            host(parsed.dst), seg?.dstPort ?: 0,
            seg?.flags ?: 0, len,
            seg?.seq ?: 0L, seg?.ack ?: 0L,
        )
    }

    fun recordInbound(buf: ByteArray, len: Int, version: Int, proto: Int, src: ByteArray, dst: ByteArray, sport: Int, dport: Int, flags: Int) {
        if (!enabled) return
        add('<', version, proto, host(src), sport, host(dst), dport, flags, len, 0, 0)
    }

    class TcpSegmentLike(val srcPort: Int, val dstPort: Int, val flags: Int, val seq: Long, val ack: Long)

    private fun add(dir: Char, version: Int, proto: Int, src: String, sport: Int, dst: String, dport: Int, flags: Int, len: Int, seq: Long, ack: Long) {
        synchronized(ring) {
            if (ring.size >= CAPACITY) ring.removeFirst()
            ring.addLast(Entry(System.currentTimeMillis(), dir, version, proto, src, sport, dst, dport, flags, len, seq, ack))
        }
    }

    fun dump(): List<Entry> = synchronized(ring) { ring.toList() }

    fun clear() = synchronized(ring) { ring.clear() }

    fun format(limit: Int = 80): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return dump().takeLast(limit).joinToString("\n") { e ->
            val proto = when (e.proto) {
                Ip.PROTO_TCP -> "TCP"
                Ip.PROTO_UDP -> "UDP"
                Ip.PROTO_ICMP -> "ICMP"
                Ip.PROTO_ICMPV6 -> "ICMP6"
                else -> "P${e.proto}"
            }
            val flagText = if (e.proto == Ip.PROTO_TCP) " ${flags(e.flags)}" else ""
            "${fmt.format(Date(e.time))} ${e.dir} $proto ${e.src}:${e.sport} -> ${e.dst}:${e.dport}" +
                "$flagText len=${e.len} seq=${e.seq} ack=${e.ack}"
        }
    }

    private fun flags(f: Int): String = buildString {
        if (f and Tcp.SYN != 0) append('S')
        if (f and Tcp.ACK != 0) append('A')
        if (f and Tcp.FIN != 0) append('F')
        if (f and Tcp.RST != 0) append('R')
        if (f and Tcp.PSH != 0) append('P')
    }

    private fun host(bytes: ByteArray): String = runCatching {
        java.net.InetAddress.getByAddress(bytes).hostAddress ?: "?"
    }.getOrDefault("?")
}
