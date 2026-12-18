package io.wlanmask.app.net

import java.net.InetAddress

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
