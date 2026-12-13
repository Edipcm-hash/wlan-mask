package io.wlanmask.app.net

import io.wlanmask.app.Logs
import io.wlanmask.app.config.ProfileType
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * UDP egress for the tunnel.
 *
 *  - DIRECT: one protected DatagramSocket per client flow (QUIC, WebRTC, games, DHT).
 *  - SOCKS5: one SOCKS5 UDP ASSOCIATE per client flow, so the proxy sees every datagram.
 *  - HTTP CONNECT: UDP is not carryable, the flow is refused.
 *
 * A UDP flow is identified by the client's source port: responses are delivered back to
 * exactly that port, which is what QUIC/WebRTC expect.
 */
class UdpForwarder(
    private val mode: ProfileType,
    private val proxyHost: String,
    private val proxyPort: Int,
    private val proxyUser: String?,
    private val proxyPass: String?,
    private val protectSocket: (java.net.Socket) -> Boolean,
    private val protectDatagram: (DatagramSocket) -> Boolean,
    private val onPayload: (clientPort: Int, data: ByteArray, offset: Int, length: Int) -> Unit,
    private val onFlowClosed: (clientPort: Int) -> Unit,
) {
    private class Flow(
        val clientPort: Int,
        val dstIp: String,
        val dstPort: Int,
        val socket: DatagramSocket,
        val relay: Socks5UdpRelay?,
        var lastActivity: Long,
    )

    private val flows = java.util.concurrent.ConcurrentHashMap<Int, Flow>()
    private val alive = AtomicBoolean(true)

    val supportsUdp: Boolean get() = mode != ProfileType.HTTP_CONNECT

    fun send(clientPort: Int, dstIp: String, dstPort: Int, data: ByteArray, offset: Int, length: Int): Boolean {
        if (!alive.get() || !supportsUdp) return false
        val flow = flows[clientPort] ?: createFlow(clientPort, dstIp, dstPort) ?: return false
        flow.lastActivity = System.currentTimeMillis()
        return if (flow.relay != null) {
            flow.relay.send(dstIp, dstPort, data, offset, length)
        } else {
            runCatching {
                flow.socket.send(DatagramPacket(data, offset, length, InetAddress.getByName(dstIp), dstPort))
                true
            }.getOrDefault(false)
        }
    }

    private fun createFlow(clientPort: Int, dstIp: String, dstPort: Int): Flow? {
        if (flows.size >= MAX_FLOWS) {
            // evict the oldest idle flow instead of failing outright
            flows.entries.minByOrNull { it.value.lastActivity }?.let { flows.remove(it.key)?.let { f -> closeFlow(f) } }
        }
        return try {
            if (mode == ProfileType.SOCKS5) {
                lateinit var flowRef: Flow
                val relay = Socks5UdpRelay.open(
                    protect = protectSocket,
                    protectUdp = protectDatagram,
                    proxyHost = proxyHost,
                    proxyPort = proxyPort,
                    user = proxyUser,
                    pass = proxyPass,
                    onPayload = { data, offset, length -> onPayload(clientPort, data, offset, length) },
                    onClosed = { flows.remove(clientPort)?.let { onFlowClosed(clientPort) } },
                ).also { it.start() }
                flowRef = Flow(clientPort, dstIp, dstPort, DatagramSocket(), relay, System.currentTimeMillis())
                flows[clientPort] = flowRef
                Logs.i("Udp", "UDP flow via SOCKS5 for client port $clientPort")
                flowRef
            } else {
                val socket = DatagramSocket()
                socket.soTimeout = 0
                if (!protectDatagram(socket)) {
                    runCatching { socket.close() }
                    return null
                }
                val flow = Flow(clientPort, dstIp, dstPort, socket, null, System.currentTimeMillis())
                flows[clientPort] = flow
                UDP_RX.execute { receiveLoop(flow) }
                Logs.d("Udp", "direct UDP flow for client port $clientPort -> $dstIp:$dstPort")
                flow
            }
        } catch (t: Throwable) {
            Logs.w("Udp", "cannot open UDP flow: ${t.message}")
            null
        }
    }

    private fun receiveLoop(flow: Flow) {
        val buf = ByteArray(65535)
        while (alive.get() && !flow.socket.isClosed) {
            try {
                val packet = DatagramPacket(buf, buf.size)
                flow.socket.receive(packet)
                flow.lastActivity = System.currentTimeMillis()
                onPayload(flow.clientPort, packet.data, packet.offset, packet.length)
            } catch (t: Throwable) {
                if (alive.get() && !flow.socket.isClosed) Logs.d("Udp", "udp rx: ${t.message}")
                break
            }
        }
        runCatching { flow.socket.close() }
    }

    /** Closes flows that have been idle; called from the tunnel's 1 s tick. */
    fun sweep(now: Long) {
        val expired = flows.entries.filter { now - it.value.lastActivity > IDLE_MS }
        for (e in expired) {
            flows.remove(e.key)
            closeFlow(e.value)
        }
    }

    fun close() {
        if (!alive.compareAndSet(true, false)) return
        flows.values.forEach { closeFlow(it) }
        flows.clear()
    }

    private fun closeFlow(flow: Flow) {
        runCatching { flow.relay?.close() }
        runCatching { flow.socket.close() }
        onFlowClosed(flow.clientPort)
    }

    fun activeFlows(): Int = flows.size

    companion object {
        private const val MAX_FLOWS = 64
        private const val IDLE_MS = 120_000L
        private val UDP_RX = Executors.newCachedThreadPool { r ->
            Thread(r, "mask-udp-rx").apply { isDaemon = true }
        }
    }
}
