package io.wlanmask.app.net

import io.wlanmask.app.Logs
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min

/**
 * A single SOCKS5 UDP association (RFC 1928 §7).
 *
 * One TCP control connection is opened to the proxy, then datagrams are wrapped in the
 * RSV|FRAG|ATYP|ADDR|PORT|DATA header and sent over a protected UDP socket. This is
 * what carries QUIC/HTTP3, WebRTC and torrent DHT traffic where the network allows it.
 */
class Socks5UdpRelay(
    private val control: Socket,
    private val udpSocket: DatagramSocket,
    private val relayHost: String,
    private val relayPort: Int,
    private val onPayload: (data: ByteArray, offset: Int, length: Int) -> Unit,
    private val onClosed: () -> Unit,
) {
    private val alive = AtomicBoolean(true)
    private val controlIn: InputStream = control.getInputStream()

    /** Keeps the TCP association open and detects the proxy closing it. */
    fun start() {
        Thread({
            try {
                val buf = ByteArray(256)
                while (alive.get() && controlIn.read(buf) >= 0) {
                    // drain keep-alives; a -1 means the association is over
                }
            } catch (_: Throwable) {
            }
            close()
        }, "mask-udp-ctl").apply { isDaemon = true }.start()

        Thread({ receiveLoop() }, "mask-udp-rx").apply { isDaemon = true }.start()
    }

    private fun receiveLoop() {
        val buf = ByteArray(65535)
        while (alive.get()) {
            try {
                val packet = DatagramPacket(buf, buf.size)
                udpSocket.receive(packet)
                val parsed = parseResponse(packet.data, packet.offset, packet.length) ?: continue
                onPayload(packet.data, packet.offset + parsed.payloadOffset, packet.length - parsed.payloadOffset)
            } catch (t: Throwable) {
                if (alive.get()) Logs.d("Udp", "relay receive: ${t.message}")
            }
        }
    }

    /** Sends one datagram to [dstIp]:[dstPort] through the association. */
    fun send(dstIp: String, dstPort: Int, payload: ByteArray, offset: Int, length: Int): Boolean {
        if (!alive.get()) return false
        return try {
            val header = buildHeader(dstIp, dstPort)
            val out = ByteArray(header.size + length)
            System.arraycopy(header, 0, out, 0, header.size)
            System.arraycopy(payload, offset, out, header.size, length)
            udpSocket.send(DatagramPacket(out, out.size, InetAddress.getByName(relayHost), relayPort))
            true
        } catch (t: Throwable) {
            Logs.d("Udp", "relay send: ${t.message}")
            false
        }
    }

    fun close() {
        if (!alive.compareAndSet(true, false)) return
        runCatching { udpSocket.close() }
        runCatching { control.close() }
        onClosed()
    }

    fun isAlive(): Boolean = alive.get()

    companion object {
        const val ATYP_IPV4 = 0x01
        const val ATYP_DOMAIN = 0x03
        const val ATYP_IPV6 = 0x04

        /** Builds the RFC 1928 UDP request header for a destination. */
        fun buildHeader(dstIp: String, dstPort: Int): ByteArray {
            // Only resolve when the destination already is an IP literal; hostnames must
            // stay hostnames so the proxy performs the lookup (no local DNS leak).
            val literal = isIpLiteral(dstIp)
            val addr = if (literal) runCatching { InetAddress.getByName(dstIp) }.getOrNull() else null
            if (addr != null && addr.address.size == 4) {
                val h = ByteArray(10)
                h[3] = ATYP_IPV4.toByte()
                System.arraycopy(addr.address, 0, h, 4, 4)
                h[8] = (dstPort ushr 8).toByte()
                h[9] = dstPort.toByte()
                return h
            }
            if (addr != null && addr.address.size == 16) {
                val h = ByteArray(22)
                h[3] = ATYP_IPV6.toByte()
                System.arraycopy(addr.address, 0, h, 4, 16)
                h[20] = (dstPort ushr 8).toByte()
                h[21] = dstPort.toByte()
                return h
            }
            // Domain name: never resolve locally, the proxy does it.
            val name = dstIp.toByteArray(Charsets.US_ASCII)
            val n = min(name.size, 255)
            val h = ByteArray(5 + n + 2)
            h[3] = ATYP_DOMAIN.toByte()
            h[4] = n.toByte()
            System.arraycopy(name, 0, h, 5, n)
            h[5 + n] = (dstPort ushr 8).toByte()
            h[6 + n] = dstPort.toByte()
            return h
        }

        private val IPV4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

        fun isIpLiteral(host: String): Boolean {
            if (IPV4.matches(host)) return true
            if (!host.contains(':')) return false
            return runCatching { InetAddress.getByName(host) }.isSuccess
        }

        /** Parses a UDP response header. */
        data class Parsed(val host: String, val port: Int, val payloadOffset: Int)

        fun parseResponse(data: ByteArray, offset: Int, length: Int): Parsed? {
            if (length < 10) return null
            var p = offset
            if (data[p].toInt() != 0 || data[p + 1].toInt() != 0 || data[p + 2].toInt() != 0) return null
            p += 3
            val atyp = data[p].toInt() and 0xFF
            p++
            val host: String
            when (atyp) {
                ATYP_IPV4 -> {
                    if (p + 4 > offset + length) return null
                    host = "${data[p].toInt() and 0xFF}.${data[p + 1].toInt() and 0xFF}." +
                        "${data[p + 2].toInt() and 0xFF}.${data[p + 3].toInt() and 0xFF}"
                    p += 4
                }
                ATYP_IPV6 -> {
                    if (p + 16 > offset + length) return null
                    host = InetAddress.getByAddress(data.copyOfRange(p, p + 16)).hostAddress ?: return null
                    p += 16
                }
                ATYP_DOMAIN -> {
                    if (p + 1 > offset + length) return null
                    val n = data[p].toInt() and 0xFF
                    p++
                    if (p + n > offset + length) return null
                    host = String(data, p, n, Charsets.US_ASCII)
                    p += n
                }
                else -> return null
            }
            if (p + 2 > offset + length) return null
            val port = ((data[p].toInt() and 0xFF) shl 8) or (data[p + 1].toInt() and 0xFF)
            p += 2
            return Parsed(host, port, p - offset)
        }

        /** Opens a control connection and performs the UDP ASSOCIATE handshake. */
        fun open(
            protect: (Socket) -> Boolean,
            protectUdp: (DatagramSocket) -> Boolean,
            proxyHost: String,
            proxyPort: Int,
            user: String?,
            pass: String?,
            onPayload: (ByteArray, Int, Int) -> Unit,
            onClosed: () -> Unit,
        ): Socks5UdpRelay {
            val control = Socket()
            control.tcpNoDelay = true
            control.soTimeout = 10_000
            if (!protect(control)) throw IOException("protect failed")
            control.connect(InetSocketAddress(proxyHost, proxyPort), 12_000)
            val out = control.getOutputStream()
            val input = control.getInputStream()

            val methods = if (user != null) byteArrayOf(0x05, 0x02, 0x00, 0x02) else byteArrayOf(0x05, 0x01, 0x00)
            out.write(methods)
            out.flush()
            val reply = ByteArray(2)
            readFully(input, reply)
            if (reply[0].toInt() != 0x05) throw IOException("SOCKS5 bad version")
            when (reply[1].toInt()) {
                0x00 -> Unit
                0x02 -> {
                    val u = (user ?: throw IOException("auth required")).toByteArray(Charsets.UTF_8)
                    val pw = (pass ?: "").toByteArray(Charsets.UTF_8)
                    val msg = ByteArray(3 + u.size + pw.size)
                    msg[0] = 0x01
                    msg[1] = u.size.toByte()
                    System.arraycopy(u, 0, msg, 2, u.size)
                    msg[2 + u.size] = pw.size.toByte()
                    System.arraycopy(pw, 0, msg, 3 + u.size, pw.size)
                    out.write(msg)
                    out.flush()
                    val auth = ByteArray(2)
                    readFully(input, auth)
                    if (auth[1].toInt() != 0x00) throw IOException("SOCKS5 auth rejected")
                }
                else -> throw IOException("SOCKS5 no acceptable auth method")
            }

            out.write(byteArrayOf(0x05, 0x03, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            out.flush()
            val head = ByteArray(4)
            readFully(input, head)
            if (head[0].toInt() != 0x05) throw IOException("SOCKS5 bad reply")
            if (head[1].toInt() != 0x00) throw IOException("SOCKS5 UDP associate refused (${head[1]})")
            val relayHost: String
            when (head[3].toInt()) {
                0x01 -> {
                    val a = ByteArray(4)
                    readFully(input, a)
                    relayHost = "${a[0].toInt() and 0xFF}.${a[1].toInt() and 0xFF}." +
                        "${a[2].toInt() and 0xFF}.${a[3].toInt() and 0xFF}"
                }
                0x04 -> {
                    val a = ByteArray(16)
                    readFully(input, a)
                    relayHost = InetAddress.getByAddress(a).hostAddress ?: throw IOException("bad relay addr")
                }
                0x03 -> {
                    val n = input.read()
                    if (n < 0) throw IOException("truncated relay addr")
                    val a = ByteArray(n)
                    readFully(input, a)
                    relayHost = String(a, Charsets.US_ASCII)
                }
                else -> throw IOException("SOCKS5 bad atyp")
            }
            val portBytes = ByteArray(2)
            readFully(input, portBytes)
            val relayPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)

            val udp = DatagramSocket()
            udp.soTimeout = 0
            if (!protectUdp(udp)) throw IOException("protect(udp) failed")
            control.soTimeout = 0

            Logs.i("Udp", "SOCKS5 UDP association via $relayHost:$relayPort")
            return Socks5UdpRelay(
                control, udp,
                if (relayHost == "0.0.0.0") proxyHost else relayHost,
                relayPort,
                onPayload,
                onClosed,
            )
        }

        private fun readFully(input: InputStream, buf: ByteArray) {
            var read = 0
            while (read < buf.size) {
                val n = input.read(buf, read, buf.size - read)
                if (n < 0) throw IOException("unexpected EOF")
                read += n
            }
        }
    }
}
