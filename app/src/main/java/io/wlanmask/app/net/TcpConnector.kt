package io.wlanmask.app.net

import android.net.VpnService
import io.wlanmask.app.Logs
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Base64

/** A live TCP connection towards the real destination (direct or proxied). */
class RemoteConnection(
    val socket: Socket,
    val input: BufferedInputStream,
    val output: BufferedOutputStream,
) {
    fun closeQuietly() {
        try {
            socket.close()
        } catch (_: Throwable) {
        }
    }
}

/**
 * Opens a TCP stream to the requested destination. Implementations must call
 * [VpnService.protect] on the socket so the tunnel does not loop into itself.
 */
class TcpConnector(
    private val protect: (Socket) -> Boolean,
    private val profile: Profile,
    private val domainLookup: (String) -> String?,
    /** (torrentBoost, largeSocketBuffers) */
    private val tuning: Pair<Boolean, Boolean> = true to true,
) {
    sealed class Profile {
        data object Direct : Profile()
        data class Socks5(val host: String, val port: Int, val user: String?, val pass: String?) : Profile()
        data class HttpConnect(val host: String, val port: Int, val user: String?, val pass: String?) : Profile()

        /** Transparent relay to a fixed upstream (used for the system's private-DNS probe). */
        data class Fixed(val host: String, val port: Int) : Profile()

        /** Explicit label: R8 renames classes, so simpleName is unreadable in release builds. */
        val label: String
            get() = when (this) {
                is Direct -> "Direct"
                is Socks5 -> "Socks5"
                is HttpConnect -> "HttpConnect"
                is Fixed -> "DoT"
            }
    }

    private val connectTimeoutMs = 15_000

    val isDirect: Boolean get() = profile is Profile.Direct || profile is Profile.Fixed

    fun connect(destIp: String, destPort: Int): RemoteConnection {
        val start = System.currentTimeMillis()
        val socket = Socket()
        try {
            // Torrent-style tuning first; the handshakes below override timeouts.
            TorrentTuning.apply(socket, boost = tuning.first, largeBuffers = tuning.second)
            socket.soTimeout = 1000
            if (!protect(socket)) throw IOException("protect() failed")
            when (val p = profile) {
                is Profile.Direct -> {
                    socket.connect(InetSocketAddress(destIp, destPort), connectTimeoutMs)
                }
                is Profile.Socks5 -> {
                    handshakeSocks5(socket, p, destIp, destPort)
                }
                is Profile.HttpConnect -> {
                    handshakeHttp(socket, p, destIp, destPort)
                }
                is Profile.Fixed -> {
                    socket.connect(InetSocketAddress(p.host, p.port), connectTimeoutMs)
                }
            }
            val input = BufferedInputStream(socket.getInputStream(), 64 * 1024)
            val output = BufferedOutputStream(socket.getOutputStream(), 64 * 1024)
            Logs.i("Tcp", "connected ${destIp}:$destPort via ${profile.label} in ${System.currentTimeMillis() - start}ms")
            return RemoteConnection(socket, input, output)
        } catch (t: Throwable) {
            try {
                socket.close()
            } catch (_: Throwable) {
            }
            throw if (t is IOException) t else IOException(t)
        }
    }

    private fun hostFor(destIp: String): String = domainLookup(destIp) ?: destIp

    private fun handshakeSocks5(socket: Socket, p: Profile.Socks5, destIp: String, destPort: Int) {
        socket.connect(InetSocketAddress(p.host, p.port), connectTimeoutMs)
        socket.soTimeout = connectTimeoutMs
        val out: OutputStream = socket.getOutputStream()
        val input = BufferedInputStream(socket.getInputStream(), 8 * 1024)

        val methods = if (p.user != null) byteArrayOf(0x05, 0x02, 0x00, 0x02) else byteArrayOf(0x05, 0x01, 0x00)
        out.write(methods)
        out.flush()
        val reply = ByteArray(2)
        readFully(input, reply)
        if (reply[0].toInt() != 0x05) throw IOException("SOCKS5 bad version")
        when (reply[1].toInt()) {
            0x00 -> Unit
            0x02 -> {
                val user = p.user ?: throw IOException("SOCKS5 auth required")
                val u = user.toByteArray(Charsets.UTF_8)
                val pw = (p.pass ?: "").toByteArray(Charsets.UTF_8)
                val msg = ByteArray(3 + u.size + pw.size)
                msg[0] = 0x01
                msg[1] = u.size.toByte()
                System.arraycopy(u, 0, msg, 2, u.size)
                msg[2 + u.size] = pw.size.toByte()
                System.arraycopy(pw, 0, msg, 3 + u.size, pw.size)
                out.write(msg)
                out.flush()
                val authReply = ByteArray(2)
                readFully(input, authReply)
                if (authReply[1].toInt() != 0x00) throw IOException("SOCKS5 auth rejected")
            }
            else -> throw IOException("SOCKS5 no acceptable auth method")
        }

        // Prefer the domain name (remote DNS) when we learned it from our own DoH answers.
        val host = hostFor(destIp)
        val isName = host != destIp
        val addr: ByteArray = if (isName) {
            host.toByteArray(Charsets.US_ASCII)
        } else {
            // The packet address is an IP literal; getByName never touches DNS here.
            val resolved = runCatching { java.net.InetAddress.getByName(host).address }.getOrNull()
                ?: throw IOException("cannot resolve $host (and proxy requires an address)")
            resolved
        }
        val req = ByteArray(4 + if (isName) 1 + addr.size else 1 + addr.size + 2)
        req[0] = 0x05
        req[1] = 0x01 // CONNECT
        req[2] = 0x00
        var p2 = 3
        if (isName) {
            req[p2++] = 0x03
            req[p2++] = addr.size.toByte()
            System.arraycopy(addr, 0, req, p2, addr.size)
            p2 += addr.size
        } else {
            req[p2++] = if (addr.size == 4) 0x01 else 0x04
            System.arraycopy(addr, 0, req, p2, addr.size)
            p2 += addr.size
        }
        req[p2++] = (destPort ushr 8).toByte()
        req[p2++] = destPort.toByte()
        out.write(req)
        out.flush()

        val head = ByteArray(4)
        readFully(input, head)
        if (head[0].toInt() != 0x05) throw IOException("SOCKS5 bad reply")
        if (head[1].toInt() != 0x00) throw IOException("SOCKS5 connect refused (${head[1]})")
        when (head[3].toInt()) {
            0x01 -> skipFully(input, 4)
            0x04 -> skipFully(input, 16)
            0x03 -> {
                val l = input.read()
                if (l < 0) throw IOException("SOCKS5 truncated")
                skipFully(input, l)
            }
            else -> throw IOException("SOCKS5 bad atyp")
        }
        skipFully(input, 2)
        socket.soTimeout = 1000
    }

    private fun handshakeHttp(socket: Socket, p: Profile.HttpConnect, destIp: String, destPort: Int) {
        socket.connect(InetSocketAddress(p.host, p.port), connectTimeoutMs)
        socket.soTimeout = connectTimeoutMs
        val out = socket.getOutputStream()
        val host = hostFor(destIp)
        val target = if (host.contains(':')) "[$host]:$destPort" else "$host:$destPort"
        val sb = StringBuilder()
        sb.append("CONNECT ").append(target).append(" HTTP/1.1\r\n")
        sb.append("Host: ").append(target).append("\r\n")
        if (p.user != null) {
            val token = Base64.getEncoder().encodeToString("${p.user}:${p.pass ?: ""}".toByteArray(Charsets.UTF_8))
            sb.append("Proxy-Authorization: Basic ").append(token).append("\r\n")
        }
        sb.append("Proxy-Connection: keep-alive\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
        out.flush()

        // Read the status line and headers byte-by-byte to avoid over-reading into the tunnel stream.
        val input = socket.getInputStream()
        val line = readLine(input)
        val parts = line.split(' ')
        if (parts.size < 2 || !parts[1].startsWith("2")) throw IOException("HTTP CONNECT failed: $line")
        var headerCount = 0
        while (headerCount++ < 64) {
            val h = readLine(input)
            if (h.isEmpty()) break
        }
        socket.soTimeout = 1000
    }

    private fun readLine(input: java.io.InputStream): String {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val c = input.read()
            if (c < 0) break
            if (prev == '\r'.code && c == '\n'.code) {
                sb.setLength(sb.length - 1)
                break
            }
            sb.append(c.toChar())
            prev = c
            if (sb.length > 4096) break
        }
        return sb.toString()
    }

    private fun readFully(input: java.io.InputStream, buf: ByteArray) {
        var read = 0
        while (read < buf.size) {
            val n = input.read(buf, read, buf.size - read)
            if (n < 0) throw IOException("unexpected EOF")
            read += n
        }
    }

    private fun skipFully(input: java.io.InputStream, n: Int) {
        var left = n
        val tmp = ByteArray(64)
        while (left > 0) {
            val r = input.read(tmp, 0, minOf(left, tmp.size))
            if (r < 0) throw IOException("unexpected EOF")
            left -= r
        }
    }

    companion object {
        fun profileFor(
            type: io.wlanmask.app.config.ProfileType,
            host: String,
            port: Int,
            user: String,
            pass: String,
        ): Profile = when (type) {
            io.wlanmask.app.config.ProfileType.DIRECT -> Profile.Direct
            io.wlanmask.app.config.ProfileType.SOCKS5 -> Profile.Socks5(
                host, port, user.ifBlank { null }, pass.ifBlank { null },
            )
            io.wlanmask.app.config.ProfileType.HTTP_CONNECT -> Profile.HttpConnect(
                host, port, user.ifBlank { null }, pass.ifBlank { null },
            )
        }
    }
}
