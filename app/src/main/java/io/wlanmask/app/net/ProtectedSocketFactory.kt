package io.wlanmask.app.net

import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.SocketFactory

/**
 * OkHttp socket factory that asks VpnService to protect every socket before it connects.
 *
 * We deliberately no longer exclude our own app from the VPN: the in-app tunnel test
 * must really traverse the tun, and the network panel should show the egress ISP. That
 * means every internal socket (DoT, DoH, UDP, upstream TCP) has to be protected so it
 * does not loop back into our own tunnel.
 */
class ProtectedSocketFactory(private val protect: (Socket) -> Boolean) : SocketFactory() {

    override fun createSocket(): Socket {
        val socket = Socket()
        if (!protect(socket)) {
            runCatching { socket.close() }
            throw IOException("VpnService.protect() failed")
        }
        return socket
    }

    override fun createSocket(host: String?, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
        createSocket().apply {
            bind(InetSocketAddress(localHost, localPort))
            connect(InetSocketAddress(host, port))
        }

    override fun createSocket(host: InetAddress?, port: Int): Socket =
        createSocket().apply { connect(InetSocketAddress(host, port)) }

    override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
        createSocket().apply {
            bind(InetSocketAddress(localAddress, localPort))
            connect(InetSocketAddress(address, port))
        }
}

/**
 * OkHttp DNS that returns fixed bootstrap addresses for the built-in DoH providers.
 * Prevents a circular lookup: when the app is inside the VPN, resolving
 * "cloudflare-dns.com" through the system resolver would go through our own tunnel and
 * the resolver would wait on itself if DoT is temporarily unavailable.
 */
class BootstrapDns(
    private val fixed: Map<String, List<InetAddress>>,
    private val fallbackLookup: ((String) -> Array<InetAddress>?)? = null,
) : okhttp3.Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        fixed[hostname.lowercase()]?.let { return it }
        fallbackLookup?.invoke(hostname)?.takeIf { it.isNotEmpty() }?.let { return it.toList() }
        return okhttp3.Dns.SYSTEM.lookup(hostname)
    }
}
