package io.wlanmask.app.core

import io.wlanmask.app.Logs
import io.wlanmask.app.config.TunnelSettings
import io.wlanmask.app.dns.DnsPath
import io.wlanmask.app.dns.DnsResolver
import io.wlanmask.app.dns.DnsResult
import io.wlanmask.app.dns.DomainTable
import io.wlanmask.app.net.Ip
import io.wlanmask.app.net.PacketSink
import io.wlanmask.app.net.RelayEngine
import io.wlanmask.app.net.Tcp
import io.wlanmask.app.net.TcpConnector
import io.wlanmask.app.net.TcpRelay
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * The userspace network stack behind the VPN interface.
 *
 * Reads IP packets from the tun descriptor, terminates TCP in userspace (so the
 * first ClientHello can be re-segmented) and answers DNS over DoH.
 */
class TunnelCore(
    private val settings: TunnelSettings,
    /** The VpnService's tun descriptor. The service owns it and closes it on stop(). */
    private val tun: android.os.ParcelFileDescriptor,
    private val protectSocket: (Socket) -> Boolean,
    private val protectDatagram: (DatagramSocket) -> Boolean,
    private val stats: TunnelStats,
    private val onDns: (DnsResult) -> Unit,
    /** Resolve via the underlying (non-VPN) network; used only to bootstrap DoH hosts. */
    private val bootstrapDns: ((String) -> Array<InetAddress>?)? = null,
    /** Called when the reader loop dies unexpectedly so the service can tear down. */
    private val onFatal: () -> Unit = {},
) : RelayEngine, PacketSink {

    private val input = FileInputStream(tun.fileDescriptor)
    private val output = FileOutputStream(tun.fileDescriptor)
    private val writeLock = Any()
    private val running = AtomicBoolean(false)
    private var readerThread: Thread? = null

    val domains = DomainTable()
    val blockList = io.wlanmask.app.dns.DomainBlockList().also { list ->
        if (settings.adBlockEnabled) {
            runCatching { list.loadBundled(aggressive = settings.paranoidBlocking) }
            for (extra in settings.adBlockWhitelist) runCatching { list.addException(extra) }
        }
    }
    val resolver = DnsResolver(
        settings, protectSocket, protectDatagram, domains, blockList, onDns,
        dropAaaa = settings.ipv6Enabled.not() || settings.profileType == io.wlanmask.app.config.ProfileType.DIRECT,
        bootstrapDns = bootstrapDns,
    )
    private val connector = TcpConnector(
        protectSocket,
        TcpConnector.profileFor(
            settings.profileType, settings.host, settings.port, settings.username, settings.password,
        ),
        domains::lookup,
        tuning = settings.torrentBoost to settings.largeSocketBuffers,
    )

    /** UDP egress: direct sockets or a SOCKS5 UDP association. */
    private val udpForwarder = io.wlanmask.app.net.UdpForwarder(
        mode = settings.profileType,
        proxyHost = settings.host,
        proxyPort = settings.port,
        proxyUser = settings.username.ifBlank { null },
        proxyPass = settings.password.ifBlank { null },
        protectSocket = protectSocket,
        protectDatagram = protectDatagram,
        onPayload = ::onUdpPayload,
        onFlowClosed = ::closeUdpFlow,
    )

    /**
     * Transparent forwarder for the platform's private-DNS probe (port 853 on the
     * advertised resolver). Splicing it to a real DoT resolver keeps strict private
     * DNS working without exposing plaintext queries.
     */
    private val doTConnector: TcpConnector by lazy {
        TcpConnector(
            protect = protectSocket,
            profile = TcpConnector.Profile.Fixed(DOT_UPSTREAM_HOST, 853),
            domainLookup = { null },
        )
    }

    private class Flow(val relay: TcpRelay)

    private val flows = ConcurrentHashMap<String, Flow>()
    private val pending = java.util.Collections.synchronizedSet(HashSet<String>())
    private val readerPool = Executors.newCachedThreadPool { r -> Thread(r, "mask-tcp-read").apply { isDaemon = true } }
    private val setupPool = Executors.newFixedThreadPool(8) { r -> Thread(r, "mask-connect").apply { isDaemon = true } }
    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "mask-sched").apply { isDaemon = true }
    }

    private val ident = AtomicLong(0)
    private val mss = if (settings.ipv6Enabled) 1340 else 1360

    fun start() {
        if (!running.compareAndSet(false, true)) return
        readerThread = Thread({ readLoop() }, "mask-tun").apply {
            priority = Thread.NORM_PRIORITY + 1
            isDaemon = true
            start()
        }
        scheduler.scheduleWithFixedDelay({ tick() }, 1, 1, TimeUnit.SECONDS)
        Logs.i("Core", "userspace stack started (mtu-aware mss=$mss, profile=${settings.profileType})")
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        Logs.i("Core", "stopping stack, ${flows.size} flows")
        // Do NOT close the tun streams here: the VpnService owns the descriptor and
        // closes its ParcelFileDescriptor right after calling stop(). Closing a second
        // owner's fd from here caused the readers to die at random (GC of our duplicate).
        runCatching { udpForwarder.close() }
        readerThread?.interrupt()
        flows.values.forEach { runCatching { it.relay.closeFromEngine() } }
        flows.clear()
        runCatching { scheduler.shutdownNow() }
        runCatching { readerPool.shutdownNow() }
        runCatching { setupPool.shutdownNow() }
        resolver.close()
        TcpRelay.DRAIN_POOL.shutdownNow()
    }

    // ---------------------------------------------------------------- packet in

    private fun readLoop() {
        val buf = ByteArray(65535)
        var packetCount = 0L
        while (running.get()) {
            val n = try {
                input.read(buf)
            } catch (t: IOException) {
                if (running.get()) Logs.w("Core", "tun read: ${t.message}")
                break
            }
            if (n <= 0) continue
            packetCount++
            try {
                handlePacket(buf, n)
            } catch (t: Throwable) {
                Logs.w("Core", "packet: ${t.javaClass.simpleName} ${t.message}")
            }
            if (packetCount % 2000L == 0L) {
                Logs.d("Core", "packets=$packetCount flows=${flows.size} dns=${resolver.queryCount}")
            }
        }
        Logs.i("Core", "reader loop exited after $packetCount packets")
        val unexpected = running.get()
        stop()
        if (unexpected) {
            Logs.w("Core", "tun reader died unexpectedly; requesting service teardown")
            runCatching { onFatal() }
        }
    }

    private fun handlePacket(buf: ByteArray, len: Int) {
        val p = Ip.parse(buf, len) ?: return
        when (p.protocol) {
            Ip.PROTO_TCP -> handleTcp(buf, p)
            Ip.PROTO_UDP -> handleUdp(buf, p)
            Ip.PROTO_ICMP -> handleIcmp(buf, p)
            Ip.PROTO_ICMPV6 -> handleIcmpV6(buf, p)
            else -> Unit
        }
    }

    private fun handleTcp(buf: ByteArray, p: Ip.Parsed) {
        val seg = Tcp.parse(buf, p.offset, p.length) ?: return
        val tcpHandshake = seg.flags and (Tcp.SYN or Tcp.FIN or Tcp.RST) != 0
        if (tcpHandshake || io.wlanmask.app.diagnostics.PacketTrace.acceptBulk()) {
            io.wlanmask.app.diagnostics.PacketTrace.recordOutbound(
                buf, p.length, p,
                io.wlanmask.app.diagnostics.PacketTrace.TcpSegmentLike(
                    seg.srcPort, seg.dstPort, seg.flags,
                    seg.seq.toLong() and 0xFFFFFFFFL, seg.ack.toLong() and 0xFFFFFFFFL,
                ),
            )
        }
        val srcIp = InetAddress.getByAddress(p.src).hostAddress ?: return
        val dstIp = InetAddress.getByAddress(p.dst).hostAddress ?: return
        val key = "$srcIp:${seg.srcPort}>$dstIp:${seg.dstPort}"
        stats.bytesUp.addAndGet(seg.payloadLength.toLong())

        val existing = flows[key]
        if (existing != null) {
            if (!existing.relay.isClosed()) existing.relay.onClientSegment(seg, buf)
            return
        }
        if (!seg.syn) {
            // Stray segment: refuse politely so the client does not wait for a timeout.
            if (!seg.rst) {
                emitTcp(
                    p.version, p.dst, p.src, seg.dstPort, seg.srcPort,
                    0, seg.seq + seg.payloadLength + (if (seg.fin) 1 else 0),
                    Tcp.RST or Tcp.ACK, 0, null, 0, 0, null,
                )
            }
            return
        }
        if (flows.size >= MAX_FLOWS) {
            Logs.w("Core", "flow limit reached, refusing $key")
            sendRstFor(p, seg)
            return
        }
        if (p.version == 6 && dstIp !in DNS_BRIDGE_IPS) {
            // IPv6 egress through the tunnel is not implemented: map the flow onto the
            // destination's IPv4 address (same hostname, learned from our own DoH
            // answers). Failure removes the pending marker so retries start fresh.
            if (!pending.add(key)) return
            val clientIp = p.src.copyOf()
            val clientPort = seg.srcPort
            setupPool.execute {
                val v4 = resolveIpv4For(dstIp)
                if (v4 == null) {
                    pending.remove(key)
                    Logs.d("Core", "no IPv4 fallback for $dstIp:${seg.dstPort}")
                    sendRstFor(p, seg)
                } else {
                    Logs.d("Core", "IPv6 $dstIp:{${seg.dstPort}} mapped to $v4")
                    startRelay(key, clientIp, p.version, clientPort, seg, v4, seg.dstPort, dstIp, seg.dstPort)
                }
            }
            return
        }
        startRelay(key, p.src.copyOf(), p.version, seg.srcPort, seg, dstIp, seg.dstPort, dstIp, seg.dstPort)
    }

    /** Creates and connects the relay for a new flow. */
    private fun startRelay(
        key: String,
        clientIp: ByteArray,
        version: Int,
        clientPort: Int,
        seg: io.wlanmask.app.net.TcpSegment,
        connectIp: String,
        connectPort: Int,
        displayIp: String,
        displayPort: Int,
    ) {
        // The platform's private-DNS resolver probes port 853 on the advertised DNS
        // server. Splice that probe to a real DoT resolver so strict private DNS keeps
        // working instead of falling back to plaintext network DNS.
        val relayConnector = if (connectPort == 853 && connectIp in DNS_BRIDGE_IPS) doTConnector else connector
        val upstreamIp = if (relayConnector === doTConnector) DOT_UPSTREAM_HOST else connectIp
        val relay = TcpRelay(
            engine = this,
            connector = relayConnector,
            destIp = displayIp,
            destPort = displayPort,
            remoteIp = connectIp,
            remotePort = connectPort,
            clientIp = clientIp,
            clientPort = clientPort,
            clientIsn = seg.seq,
            clientWindowScale = seg.windowScale ?: 0,
            mss = mss,
            version = version,
            splitEnabled = settings.dpiEvasionEnabled,
            splitMode = settings.splitMode,
            fragmentSize = settings.fragmentSize,
            fragmentDelayMs = settings.fragmentDelayMs,
            sniObfuscate = settings.sniObfuscate,
            splitTlsRecords = settings.splitTlsRecords,
            trafficMasking = settings.trafficMasking,
            maskingLevel = settings.maskingLevel,
            readPool = readerPool,
        )
        val prev = flows.putIfAbsent(key, Flow(relay))
        if (prev != null) {
            pending.remove(key)
            prev.relay.onClientSegment(seg, ByteArray(0))
            return
        }
        pending.remove(key)
        stats.connections.incrementAndGet()
        setupPool.execute {
            var conn: io.wlanmask.app.net.RemoteConnection? = null
            try {
                conn = relayConnector.connect(upstreamIp, connectPort)
                relay.startWith(conn)
            } catch (t: Throwable) {
                Logs.w("Core", "connect $upstreamIp:$connectPort failed: ${t.message}")
                stats.connectionsFailed.incrementAndGet()
                relay.startWith(null)
            }
        }
    }

    /** Blocking A-record lookup used for the IPv6 -> IPv4 fallback. */
    private fun resolveIpv4For(ip: String): String? {
        val name = domains.lookup(ip) ?: return null
        return runCatching {
        val query = io.wlanmask.app.dns.DnsBridgeQuery.aRecord(name)
            val response = java.util.concurrent.CompletableFuture<ByteArray?>()
            resolver.resolveAsync(query) { res, _ -> response.complete(res) }
            val msg = response.get(6, java.util.concurrent.TimeUnit.SECONDS)
            val parsed = msg?.let { io.wlanmask.app.dns.DnsWire.parse(it) }
            parsed?.answers?.firstOrNull { it.type == 1 && it.data.size == 4 }?.let {
                "${it.data[0].toInt() and 0xFF}.${it.data[1].toInt() and 0xFF}.${it.data[2].toInt() and 0xFF}.${it.data[3].toInt() and 0xFF}"
            }
        }.getOrNull()
    }

    private fun sendRstFor(p: Ip.Parsed, seg: io.wlanmask.app.net.TcpSegment) {
        emitTcp(
            p.version, p.dst, p.src, seg.dstPort, seg.srcPort,
            0, seg.seq + 1, Tcp.RST or Tcp.ACK, 0, null, 0, 0, null,
        )
    }

    private fun handleUdp(buf: ByteArray, p: Ip.Parsed) {
        val srcPort = Ip.readU16(buf, p.offset)
        val dstPort = Ip.readU16(buf, p.offset + 2)
        val payloadOff = p.offset + 8
        val payloadLen = p.length - 8
        if (payloadLen < 1) return
        if (dstPort == 53 && srcPort != 53) {
            if (payloadLen < 12) return
            stats.bytesUp.addAndGet(payloadLen.toLong())
            val query = buf.copyOfRange(payloadOff, payloadOff + payloadLen)
            val srcIp = p.src.copyOf()
            val dstIp = p.dst.copyOf()
            val version = p.version
            resolver.resolveAsync(query) { response, path ->
                if (response != null) {
                    deliverUdp(
                        version, dstIp, srcIp, 53, srcPort,
                        response, response.size,
                    )
                } else {
                    Logs.d("Core", "DNS failed for ${io.wlanmask.app.dns.DnsWire.firstQuestionKey(query)}")
                }
            }
            return
        }
        // UDP egress: QUIC/HTTP3, WebRTC, games and torrent DHT all ride here.
        if (settings.quicEnabled && udpForwarder.supportsUdp) {
            val dstIp = InetAddress.getByAddress(p.dst).hostAddress
            if (dstIp != null) {
                val mapped = if (p.version == 6 && dstIp !in DNS_BRIDGE_IPS) {
                    domains.lookup(dstIp)?.let { name -> resolveIpv4For(dstIp) } ?: dstIp
                } else dstIp
                val version = p.version
                val clientIp = p.src.copyOf()
                recordUdpFlow(srcPort, version, clientIp, p.dst.copyOf(), dstPort)
                stats.bytesUp.addAndGet(payloadLen.toLong())
                val sent = udpForwarder.send(srcPort, mapped, dstPort, buf, payloadOff, payloadLen)
                if (sent) return
            }
        }
        stats.udpBlocked.incrementAndGet()
        if (settings.blockUdp) {
            sendIcmpPortUnreachable(buf, p, payloadOff - 8)
        }
    }

    // ---------------------------------------------------------------- UDP flows

    private class UdpFlowDest(
        val version: Int,
        val clientIp: ByteArray,
        val serverIp: ByteArray,
        val serverPort: Int,
    )

    private val udpDest = ConcurrentHashMap<Int, UdpFlowDest>()

    private fun recordUdpFlow(clientPort: Int, version: Int, clientIp: ByteArray, serverIp: ByteArray, serverPort: Int) {
        udpDest[clientPort] = UdpFlowDest(version, clientIp, serverIp, serverPort)
    }

    private fun onUdpPayload(clientPort: Int, data: ByteArray, offset: Int, length: Int) {
        val dest = udpDest[clientPort] ?: return
        deliverUdp(dest.version, dest.serverIp, dest.clientIp, dest.serverPort, clientPort, data, length, offset)
    }

    private fun closeUdpFlow(clientPort: Int) {
        udpDest.remove(clientPort)
    }

    private fun handleIcmp(buf: ByteArray, p: Ip.Parsed) {
        // Answer echo requests aimed at the tunnel itself (connectivity checks).
        if (p.length < 8) return
        val type = buf[p.offset].toInt() and 0xFF
        if (type != 8) return // echo request only
        val rest = buf.copyOfRange(p.offset + 4, p.offset + p.length)
        val reply = ByteArray(p.length)
        reply[0] = 0 // echo reply
        reply[1] = 0
        reply[2] = 0
        reply[3] = 0 // checksum placeholder
        System.arraycopy(rest, 0, reply, 4, rest.size)
        val c = Ip.checksum(reply, 0, reply.size)
        reply[2] = (c ushr 8).toByte()
        reply[3] = c.toByte()
        Ip.emit(this, 4, p.dst, p.src, Ip.PROTO_ICMP, reply, reply.size) { nextIdent() }
    }

    private fun handleIcmpV6(buf: ByteArray, p: Ip.Parsed) {
        if (p.length < 8) return
        val type = buf[p.offset].toInt() and 0xFF
        if (type == 128) { // echo request
            val body = buf.copyOfRange(p.offset + 4, p.offset + p.length)
            val reply = ByteArray(p.length)
            reply[0] = 129.toByte()
            System.arraycopy(body, 0, reply, 4, body.size)
            val pseudo = pseudo6(p.dst, p.src, Ip.PROTO_ICMPV6, p.length)
            val c = Ip.checksum(reply, 0, reply.size, pseudo)
            reply[2] = (c ushr 8).toByte()
            reply[3] = c.toByte()
            Ip.emit(this, 6, p.dst, p.src, Ip.PROTO_ICMPV6, reply, reply.size) { nextIdent() }
            return
        }
        if (type == 135) { // neighbor solicitation for our tunnel address
            val target = buf.copyOfRange(p.offset + 8, p.offset + 24)
            val na = ByteArray(32)
            na[0] = 136.toByte() // neighbor advertisement
            na[1] = 0
            // flags: solicited + override
            na[4] = 0x60
            System.arraycopy(target, 0, na, 8, 16)
            na[16] = 2 // target link-layer address option
            na[17] = 1
            // Use a synthetic, stable "MAC" derived from the target.
            na[18] = 0x02
            na[19] = 0x41
            na[20] = 0x47
            na[21] = target[15]
            na[22] = target[14]
            na[23] = target[13]
            val pseudo = pseudo6(p.dst, p.src, Ip.PROTO_ICMPV6, na.size)
            val c = Ip.checksum(na, 0, na.size, pseudo)
            na[2] = (c ushr 8).toByte()
            na[3] = c.toByte()
            Ip.emit(this, 6, target, p.src, Ip.PROTO_ICMPV6, na, na.size) { nextIdent() }
        }
    }

    private fun pseudo6(src: ByteArray, dst: ByteArray, proto: Int, len: Int): Long {
        var sum = 0L
        var i = 0
        while (i < 16) {
            sum += ((src[i].toInt() and 0xFF) shl 8) or (src[i + 1].toInt() and 0xFF)
            sum += ((dst[i].toInt() and 0xFF) shl 8) or (dst[i + 1].toInt() and 0xFF)
            i += 2
        }
        sum += proto.toLong()
        sum += len.toLong()
        return sum
    }

    private fun sendIcmpPortUnreachable(original: ByteArray, p: Ip.Parsed, originalIpLen: Int) {
        if (p.version != 4) return
        val quoted = original.copyOfRange(0, minOf(original.size, 20 + 8))
        val icmp = ByteArray(8 + quoted.size)
        icmp[0] = 3 // destination unreachable
        icmp[1] = 3 // port unreachable
        System.arraycopy(quoted, 0, icmp, 8, quoted.size)
        val c = Ip.checksum(icmp, 0, icmp.size)
        icmp[2] = (c ushr 8).toByte()
        icmp[3] = c.toByte()
        Ip.emit(this, 4, p.dst, p.src, Ip.PROTO_ICMP, icmp, icmp.size) { nextIdent() }
    }

    /** Writes a UDP datagram back to the app, fragmenting at the IP layer when needed. */
    private fun deliverUdp(
        version: Int,
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray,
        len: Int,
        offset: Int = 0,
    ) {
        val headerLen = 8
        val total = headerLen + len
        val seg = ByteArray(total)
        Ip.putU16(seg, 0, srcPort)
        Ip.putU16(seg, 2, dstPort)
        Ip.putU16(seg, 4, total)
        System.arraycopy(payload, offset, seg, headerLen, len)
        val pseudo = if (srcIp.size == 4) {
            Ip.pseudoHeaderSum(4, srcIp, dstIp, Ip.PROTO_UDP, total)
        } else {
            pseudo6(srcIp, dstIp, Ip.PROTO_UDP, total)
        }
        val c = Ip.checksum(seg, 0, total, pseudo)
        val cs = if (c == 0) 0xFFFF else c
        seg[6] = (cs ushr 8).toByte()
        seg[7] = cs.toByte()

        val mtu = if (srcIp.size == 4) 1400 else 1380
        if (srcIp.size == 4 && 20 + total > mtu) {
            fragmentV4(srcIp, dstIp, seg, total, mtu - 20)
            return
        }
        // IPv6: do not fragment; oversized answers are truncated by the resolver path.
        Ip.emit(this, version, srcIp, dstIp, Ip.PROTO_UDP, seg, total) { nextIdent() }
    }

    private fun fragmentV4(src: ByteArray, dst: ByteArray, seg: ByteArray, total: Int, maxPayload: Int) {
        var off = 0
        val chunk = (maxPayload / 8) * 8
        while (off < total) {
            val n = minOf(chunk, total - off)
            val last = off + n >= total
            val ipLen = 20
            val out = ByteArray(ipLen + n)
            Ip.writeV4Header(out, src, dst, Ip.PROTO_UDP, n, nextIdent())
            // Recompute flags/fragment offset field.
            val fragOff = off / 8
            val flags = (if (last) 0 else 0x2000) or (fragOff and 0x1FFF)
            Ip.putU16(out, 6, flags)
            out[10] = 0
            out[11] = 0
            val hc = Ip.checksum(out, 0, 20)
            out[10] = (hc ushr 8).toByte()
            out[11] = hc.toByte()
            System.arraycopy(seg, off, out, ipLen, n)
            send(out, out.size)
            off += n
        }
    }

    // --------------------------------------------------------------- packet out

    override fun emitTcp(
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
    ) {
        val maxPayload = if (src.size == 4) 1400 - 20 - 20 - 10 else 1400 - 40 - 20 - 10
        if (payloadLength <= maxPayload || flags and Tcp.SYN != 0) {
            Tcp.writeSegment(this, version, src, dst, srcPort, dstPort, seq, ack, flags, window, payload, payloadOffset, payloadLength, options) { nextIdent() }
            return
        }
        var off = 0
        var s = seq
        while (off < payloadLength) {
            val n = minOf(maxPayload, payloadLength - off)
            Tcp.writeSegment(this, version, src, dst, srcPort, dstPort, s, ack, flags, window, payload, payloadOffset + off, n, null) { nextIdent() }
            off += n
            s += n
        }
    }

    override fun send(buf: ByteArray, len: Int) {
        if (!running.get()) return
        runCatching {
            val p = Ip.parse(buf, len)
            if (p != null) {
                when (p.protocol) {
                    Ip.PROTO_TCP -> {
                        val seg = Tcp.parse(buf, p.offset, p.length)
                        val tcpHandshake = (seg?.flags ?: 0) and (Tcp.SYN or Tcp.FIN or Tcp.RST) != 0
                        if (tcpHandshake || io.wlanmask.app.diagnostics.PacketTrace.acceptBulk()) {
                            io.wlanmask.app.diagnostics.PacketTrace.recordInbound(
                                buf, p.length, p.version, p.protocol, p.src, p.dst,
                                seg?.srcPort ?: 0, seg?.dstPort ?: 0, seg?.flags ?: 0,
                            )
                        }
                    }
                    Ip.PROTO_UDP -> {
                        val sport = Ip.readU16(buf, p.offset)
                        val dport = Ip.readU16(buf, p.offset + 2)
                        if (sport == 53 || dport == 53 || io.wlanmask.app.diagnostics.PacketTrace.acceptBulk()) {
                            io.wlanmask.app.diagnostics.PacketTrace.recordInbound(
                                buf, p.length, p.version, p.protocol, p.src, p.dst,
                                sport, dport, 0,
                            )
                        }
                    }
                }
            }
        }
        synchronized(writeLock) {
            try {
                output.write(buf, 0, len)
            } catch (t: IOException) {
                Logs.w("Core", "tun write failed: ${t.message}")
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    override fun schedule(delayMs: Long, action: () -> Unit) {
        if (delayMs <= 0) {
            runCatching { action() }
        } else {
            runCatching { scheduler.schedule({ runCatching { action() } }, delayMs, TimeUnit.MILLISECONDS) }
        }
    }

    override fun domainFor(ip: String): String? = domains.lookup(ip)

    override fun onRelayClosed(relay: TcpRelay) {
        flows.entries.firstOrNull { it.value.relay === relay }?.let { flows.remove(it.key, it.value) }
        stats.activeConnections.set(flows.size.toLong())
    }

    override fun statsBytesUp(n: Int) {
        stats.bytesUp.addAndGet(n.toLong())
    }

    override fun statsBytesDown(n: Int) {
        stats.bytesDown.addAndGet(n.toLong())
    }

    private fun nextIdent(): Int = (ident.incrementAndGet() and 0xFFFF).toInt()

    private fun tick() {
        val now = System.currentTimeMillis()
        stats.activeConnections.set(flows.size.toLong())
        stats.uptimeMs = now - stats.startedAt
        for (f in flows.values) {
            try {
                f.relay.onTick(now)
                if (f.relay.idleFor(now) > IDLE_TIMEOUT_MS) f.relay.closeFromEngine()
            } catch (_: Throwable) {
            }
        }
        runCatching { udpForwarder.sweep(now) }
        stats.udpFlows.set(udpForwarder.activeFlows().toLong())
    }

    companion object {
        private const val MAX_FLOWS = 160
        private const val IDLE_TIMEOUT_MS = 5 * 60_000L

        private val DNS_BRIDGE_IPS = setOf("10.7.0.2", "fd00:a6e1::2")
        private const val DOT_UPSTREAM_HOST = "1.1.1.1"
    }
}
