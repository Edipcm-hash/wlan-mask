package io.wlanmask.app.net

import io.wlanmask.app.Logs
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.ArrayDeque
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

/** Engine services needed by a relay. Implemented by the tunnel core. */
interface RelayEngine {
    fun emitTcp(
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
        options: Tcp.Options?,
    )

    fun schedule(delayMs: Long, action: () -> Unit)
    fun domainFor(ip: String): String?
    fun onRelayClosed(relay: TcpRelay)
    fun statsBytesUp(n: Int)
    fun statsBytesDown(n: Int)
}

/**
 * One TCP connection proxied through the userspace stack.
 *
 * The app side talks to us with synthetic packets; the far side is a real
 * blocking socket. Bytes are forwarded untouched except for the first
 * ClientHello, which the DPI-evasion layer re-segments.
 */
class TcpRelay(
    private val engine: RelayEngine,
    private val connector: TcpConnector,
    /** Address the app believes it is talking to; used for every synthesised packet. */
    private val destIp: String,
    private val destPort: Int,
    /** Address actually connected to (differs for the IPv6 -> IPv4 fallback). */
    private val remoteIp: String = destIp,
    private val remotePort: Int = destPort,
    private val clientIp: ByteArray,
    private val clientPort: Int,
    val clientIsn: Int,
    clientWindowScale: Int,
    private val mss: Int,
    private val version: Int,
    private val splitEnabled: Boolean,
    private val splitMode: io.wlanmask.app.config.SplitMode,
    private val fragmentSize: Int,
    private val fragmentDelayMs: Int,
    private val sniObfuscate: Boolean,
    private val splitTlsRecords: Boolean = false,
    private val trafficMasking: Boolean = false,
    private val maskingLevel: Int = 1,
    private val readPool: ExecutorService,
) {
    val id = "$destIp:$destPort"
    val createdAt = System.currentTimeMillis()
    val isPlainDirect = connector.isDirect

    private val serverIsn: Int = java.security.SecureRandom().nextInt()
    @Volatile private var rcvNxt: Int = clientIsn + 1
    @Volatile private var sndNxt: Int = serverIsn + 1
    @Volatile private var sndUna: Int = serverIsn + 1
    @Volatile private var clientWindow: Int = 65535
    private val clientScale = clientWindowScale.coerceIn(0, 14)

    private val lock = Object()
    private val outQueue = ArrayDeque<Chunk>()
    private var outQueuedBytes = 0
    private var inflight = 0
    private var firstPayloadSeen = false
    private var closed = false
    private var clientFin = false
    private var remoteEof = false
    private var finSent = false
    private var drainRunning = false
    private var remoteReady = false
    /** True once the client acknowledged our SYN-ACK; SYN retransmits then get dropped. */
    private var established = false
    @Volatile private var lastActivity = System.currentTimeMillis()
    private val outstanding = ArrayList<Outstanding>()

    @Volatile private var remote: RemoteConnection? = null
    private val readerStarted = AtomicBoolean(false)

    @Volatile var hostname: String? = null
    val bytesUp = AtomicLong(0)
    val bytesDown = AtomicLong(0)

    private class Outstanding(
        val seq: Int,
        val payload: ByteArray?,
        val payloadOffset: Int,
        val payloadLength: Int,
        val flags: Int,
        var sentAt: Long,
        var retries: Int,
    )

    private class Chunk(val data: ByteArray, val off: Int, val len: Int)

    private val sndWnd: Int get() = (clientWindow shl clientScale).coerceAtMost(4 shl 20)
    private val maxInflight = 96 * 1024
    private val windowAdv = 65535

    fun startWith(connection: RemoteConnection?) {
        if (closed) {
            connection?.closeQuietly()
            return
        }
        if (connection == null) {
            sendRst()
            markClosed()
            return
        }
        remote = connection
        remoteReady = true
        lastActivity = System.currentTimeMillis()
        sendSynAck()
        startReader()
    }

    private fun sendSynAck() {
        engine.emitTcp(
            version, clientIp, destAddrBytes, destPort, clientPort,
            serverIsn, rcvNxt, Tcp.SYN or Tcp.ACK, windowAdv,
            null, 0, 0, Tcp.Options(mss = mss, windowScale = 0, sackPermitted = false),
        )
    }

    private val destAddrBytes: ByteArray by lazy {
        runCatching { java.net.InetAddress.getByName(destIp).address }.getOrDefault(ByteArray(4))
    }

    /** Entry point for client segments (tunnel reader thread). */
    fun onClientSegment(seg: TcpSegment, buf: ByteArray) {
        if (closed) return
        lastActivity = System.currentTimeMillis()
        if (seg.window > 0) clientWindow = seg.window
        synchronized(lock) {
            if (seg.ackFlag) handleAck(seg.ack)
            if (seg.rst) {
                Logs.d("Tcp", "RST from client $id")
                markClosedLocked()
                return
            }
            if (seg.syn) {
                // Retransmitted SYN before the handshake completes: repeat the SYN-ACK.
                // After establishment a stray SYN means the client restarted the flow.
                if (!established) sendSynAck() else sendAck()
                return
            }
            if (!established) {
                // The ACK completing our handshake.
                established = true
                Logs.d("Tcp", "handshake complete $id")
            }
            if (seg.payloadLength > 0) {
                val diff = seg.seq - rcvNxt
                if (diff == 0) {
                    acceptData(buf, seg.payloadOffset, seg.payloadLength)
                    rcvNxt += seg.payloadLength
                    engine.statsBytesUp(seg.payloadLength)
                }
                // In-order, duplicate and gap all get an ACK; the peer retransmits gaps.
                sendAck()
            }
            if (seg.fin && !clientFin) {
                clientFin = true
                rcvNxt += 1
                sendAck()
                maybeShutdownWrite()
            }
            if (seg.payloadLength == 0 && !seg.syn && !seg.fin && !seg.rst) sendAck()
        }
    }

    private fun handleAck(ack: Int) {
        if (Tcp.le(ack, sndUna) || Tcp.gt(ack, sndNxt)) return
        val newlyAcked = ack - sndUna
        sndUna = ack
        inflight = (inflight - newlyAcked).coerceAtLeast(0)
        if (outstanding.isNotEmpty()) outstanding.removeIf { Tcp.le(it.seq + it.payloadLength, ack) }
        lock.notifyAll()
    }

    private fun acceptData(buf: ByteArray, off: Int, len: Int) {
        if (!firstPayloadSeen && splitEnabled) {
            firstPayloadSeen = true
            val copy = buf.copyOfRange(off, off + len)
            val ranges = io.wlanmask.app.dpi.ClientHelloSplitter.plan(
                copy, copy.size, true, splitMode, fragmentSize, sniObfuscate,
            )
            if (ranges.size > 1) {
                val host = io.wlanmask.app.dpi.ClientHelloSplitter.peekHost(copy, copy.size)
                hostname = host
                val ech = io.wlanmask.app.dpi.TlsEch.detect(copy, copy.size)
                Logs.d(
                    "Split",
                    "ClientHello -> ${ranges.size} fragments (${host ?: destIp})" +
                        (if (ech?.hasEch == true) " · ECH" else if (ech != null) " · no-ECH" else ""),
                )
                ranges.forEachIndexed { index, r ->
                    if (index == 0) {
                        enqueueLocked(Chunk(copy, r.offset, r.length))
                    } else {
                        engine.schedule(fragmentDelayMs.toLong() * index) {
                            synchronized(lock) {
                                if (!closed) enqueueLocked(Chunk(copy, r.offset, r.length))
                            }
                        }
                    }
                }
                return
            }
        }
        firstPayloadSeen = true
        val copy = buf.copyOfRange(off, off + len)
        // TLS 1.3: send each encrypted record as its own segment.
        val recordCuts = io.wlanmask.app.dpi.TlsRecordSplitter.planRecords(copy, copy.size, splitTlsRecords)
        if (recordCuts != null) {
            var prev = 0
            recordCuts.forEachIndexed { i, cut ->
                if (i == 0) enqueueLocked(Chunk(copy, prev, cut - prev)) else scheduleChunk(copy, prev, cut - prev)
                prev = cut
            }
            if (prev < copy.size) scheduleChunk(copy, prev, copy.size - prev)
            return
        }
        // Statistical masking: randomise the segment boundaries of bulk data.
        if (trafficMasking && copy.size > 200) {
            val ranges = io.wlanmask.app.dpi.TlsRecordSplitter.maskedRanges(copy.size, mss, maskingLevel, true)
            var first = true
            for ((o, l) in ranges) {
                if (first) {
                    enqueueLocked(Chunk(copy, o, l))
                    first = false
                } else {
                    scheduleChunk(copy, o, l, io.wlanmask.app.dpi.TlsRecordSplitter.maskingDelayMs(maskingLevel, true))
                }
            }
            return
        }
        enqueueLocked(Chunk(copy, 0, copy.size))
    }

    private fun scheduleChunk(data: ByteArray, off: Int, len: Int, delayMs: Long = 0) {
        if (delayMs <= 0) {
            synchronized(lock) { if (!closed) enqueueLocked(Chunk(data, off, len)) }
        } else {
            engine.schedule(delayMs) {
                synchronized(lock) { if (!closed) enqueueLocked(Chunk(data, off, len)) }
            }
        }
    }
    private fun enqueueLocked(chunk: Chunk) {
        outQueue.addLast(chunk)
        outQueuedBytes += chunk.len
        if (outQueuedBytes > 512 * 1024) {
            Logs.w("Tcp", "send queue overflow $id")
            markClosedLocked()
            return
        }
        if (!drainRunning) {
            drainRunning = true
            DRAIN_POOL.execute { drainLoop() }
        }
        lock.notifyAll()
    }

    private fun drainLoop() {
        while (true) {
            val chunk: Chunk
            synchronized(lock) {
                while (true) {
                    if (closed) {
                        drainRunning = false
                        return
                    }
                    val head = outQueue.peekFirst()
                    if (head == null) {
                        drainRunning = false
                        maybeShutdownWrite()
                        return
                    }
                    if (inflight + head.len > maxInflight || inflight >= sndWnd) {
                        try {
                            lock.wait(100)
                        } catch (_: InterruptedException) {
                            drainRunning = false
                            return
                        }
                        continue
                    }
                    chunk = outQueue.removeFirst()
                    outQueuedBytes -= chunk.len
                    break
                }
            }
            try {
                val out = remote?.output ?: run {
                    synchronized(lock) { drainRunning = false }
                    return
                }
                out.write(chunk.data, chunk.off, chunk.len)
                out.flush()
                val seqAtSend: Int
                synchronized(lock) {
                    if (closed) return
                    seqAtSend = sndNxt
                    outstanding.add(Outstanding(seqAtSend, chunk.data, chunk.off, chunk.len, Tcp.ACK, System.currentTimeMillis(), 0))
                    sndNxt += chunk.len
                    inflight += chunk.len
                }
                engine.emitTcp(
                    version, clientIp, destAddrBytes, destPort, clientPort,
                    seqAtSend, rcvNxt, Tcp.ACK, windowAdv, chunk.data, chunk.off, chunk.len, null,
                )
            } catch (t: Throwable) {
                Logs.w("Tcp", "remote write failed $id: ${t.message}")
                synchronized(lock) {
                    if (!closed) {
                        sendRst()
                        markClosedLocked()
                    }
                    drainRunning = false
                }
                return
            }
        }
    }

    private fun maybeShutdownWrite() {
        if (clientFin && outQueue.isEmpty() && remoteReady && !closed) {
            runCatching { remote?.socket?.shutdownOutput() }
            remoteEof = true
        }
    }

    private fun sendAck() {
        engine.emitTcp(
            version, clientIp, destAddrBytes, destPort, clientPort,
            sndNxt, rcvNxt, Tcp.ACK, windowAdv, null, 0, 0, null,
        )
    }

    private fun sendRst() {
        if (closed) return
        runCatching {
            engine.emitTcp(
                version, clientIp, destAddrBytes, destPort, clientPort,
                sndNxt, rcvNxt, Tcp.RST or Tcp.ACK, 0, null, 0, 0, null,
            )
        }
    }

    private fun startReader() {
        if (!readerStarted.compareAndSet(false, true)) return
        readPool.execute { readLoop() }
    }

    private fun readLoop() {
        val input: InputStream = remote?.input ?: return
        val buf = ByteArray(16 * 1024)
        while (true) {
            synchronized(lock) { if (closed) return }
            try {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                bytesDown.addAndGet(n.toLong())
                engine.statsBytesDown(n)
                var off = 0
                while (off < n) {
                    var room = 0
                    synchronized(lock) {
                        while (!closed && (inflight + (n - off) > maxInflight || inflight >= sndWnd)) {
                            try {
                                lock.wait(250)
                            } catch (_: InterruptedException) {
                                return
                            }
                        }
                        if (closed) return
                        room = min(mss, n - off)
                        val seqAtSend = sndNxt
                        engine.emitTcp(
                            version, destAddrBytes, clientIp, destPort, clientPort,
                            seqAtSend, rcvNxt, Tcp.ACK or Tcp.PSH, windowAdv,
                            buf, off, room, null,
                        )
                        outstanding.add(Outstanding(seqAtSend, buf.copyOfRange(off, off + room), 0, room, Tcp.ACK or Tcp.PSH, System.currentTimeMillis(), 0))
                        sndNxt += room
                        inflight += room
                        lock.notifyAll()
                    }
                    off += room
                }
            } catch (_: SocketTimeoutException) {
                if (System.currentTimeMillis() - lastActivity > 180_000) {
                    Logs.d("Tcp", "idle timeout $id")
                    break
                }
            } catch (t: IOException) {
                if (!closed) sendRst()
                break
            }
        }
        synchronized(lock) {
            if (closed) return
        }
        sendFin()
        synchronized(lock) {
            if (clientFin) markClosedLocked()
        }
    }

    private fun sendFin() {
        synchronized(lock) {
            if (finSent || closed) return
            finSent = true
            engine.emitTcp(
                version, clientIp, destAddrBytes, destPort, clientPort,
                sndNxt, rcvNxt, Tcp.FIN or Tcp.ACK, windowAdv, null, 0, 0, null,
            )
            outstanding.add(Outstanding(sndNxt, null, 0, 1, Tcp.FIN, System.currentTimeMillis(), 0))
            sndNxt += 1
            lock.notifyAll()
        }
    }

    /** Called by the scheduler every second. */
    fun onTick(now: Long) {
        val resend: List<Outstanding>
        synchronized(lock) {
            if (closed) return
            if (outstanding.isEmpty()) return
            resend = outstanding.filter { now - it.sentAt > 1200 }
            if (resend.isEmpty()) return
            if (resend.any { it.retries > 5 }) {
                Logs.w("Tcp", "retransmit limit $id")
                sendRst()
                markClosedLocked()
                return
            }
            for (o in resend) {
                o.retries++
                o.sentAt = now
            }
        }
        for (o in resend) {
            engine.emitTcp(
                version, clientIp, destAddrBytes, destPort, clientPort,
                o.seq, rcvNxt, o.flags, windowAdv, o.payload, o.payloadOffset, o.payloadLength, null,
            )
        }
    }

    fun closeFromEngine() {
        synchronized(lock) { markClosedLocked() }
    }

    private fun markClosed() {
        synchronized(lock) { markClosedLocked() }
    }

    private fun markClosedLocked() {
        if (closed) return
        closed = true
        outQueue.clear()
        outstanding.clear()
        inflight = 0
        lock.notifyAll()
        val r = remote
        remote = null
        r?.closeQuietly()
        engine.onRelayClosed(this)
        Logs.d("Tcp", "closed $id up=${bytesUp.get()} down=${bytesDown.get()}")
    }

    fun isClosed(): Boolean = closed
    fun idleFor(now: Long): Long = now - lastActivity

    companion object {
        val DRAIN_POOL: ExecutorService = Executors.newCachedThreadPool { r ->
            Thread(r, "mask-drain").apply { isDaemon = true }
        }
    }
}
