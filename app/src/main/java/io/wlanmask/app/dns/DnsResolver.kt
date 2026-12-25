package io.wlanmask.app.dns

import io.wlanmask.app.Logs
import io.wlanmask.app.config.TunnelSettings
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Where an answer came from. */
enum class DnsPath { DOT, DOH, CACHE, FALLBACK, FAILED, BLOCKED, EXCEPTION }

data class DnsResult(val response: ByteArray?, val path: DnsPath, val host: String?, val elapsedMs: Long)

/**
 * Encrypted DNS resolver. Prefers DNS-over-TLS (fast, one connection, query pipelining
 * friendly) with DNS-over-HTTPS as an independent fallback, then plain UDP only when
 * the user explicitly allowed it and no proxy profile is active.
 */
class DnsResolver(
    private val settings: TunnelSettings,
    private val protectSocket: (Socket) -> Boolean,
    private val protectDatagram: (DatagramSocket) -> Boolean,
    val domains: DomainTable,
    private val blockList: DomainBlockList? = null,
    private val onResult: (DnsResult) -> Unit,
    private val dropAaaa: Boolean = true,
    /** Resolve via the underlying (non-VPN) network; used only to bootstrap DoH hosts. */
    private val bootstrapDns: ((String) -> Array<InetAddress>?)? = null,
) {
    private class CacheEntry(val response: ByteArray, val expiresAt: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    /** Fixed provider IPs so DoH never needs a system DNS lookup of its own hostname. */
    private val providerIps: Map<String, List<InetAddress>> = buildMap {
        fun add(host: String, vararg ips: String) {
            put(host, ips.map { InetAddress.getByName(it) })
        }
        add("cloudflare-dns.com", "104.16.248.249", "104.16.249.249")
        add("dns.google", "8.8.8.8", "8.8.4.4")
        add("dns.quad9.net", "9.9.9.9", "149.112.112.112")
    }

    // Deliberately no custom socketFactory: with fixed bootstrap IPs the DoH request rides
    // our own VPN tunnel (its TCP stack connects upstream with protected sockets). This
    // keeps DNS-over-HTTPS working; asking VpnService.protect() for OkHttp's socket failed.
    private val client: OkHttpClient = OkHttpClient.Builder()
        .dns(io.wlanmask.app.net.BootstrapDns(providerIps, bootstrapDns))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val media = "application/dns-message".toMediaType()
    private val fallbackServers = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9")

    // --- DNS-over-TLS state -------------------------------------------------
    private val dotLock = Any()
    private var dotSocket: SSLSocket? = null
    private var dotIn: DataInputStream? = null
    private var dotOut: DataOutputStream? = null
    private var dotFailures = 0
    @Volatile
    private var dotDisabledUntil = 0L

    @Volatile var queryCount = 0L
        private set
    @Volatile var cacheHits = 0L
        private set
    @Volatile var failures = 0L
        private set

    fun resolveAsync(query: ByteArray, cb: (ByteArray?, DnsPath) -> Unit) {
        val key = DnsWire.firstQuestionKey(query)
        val started = System.currentTimeMillis()
        if (key == null) {
            cb(null, DnsPath.FAILED)
            return
        }
        // 0) Blocklist: answer locally so the client fails instantly and no query
        //    ever leaves the device for a known ad/tracker domain.
        if (blockList != null && queryCount >= 0) {
            val host = key.substringAfter('|')
            if (blockList.isBlocked(host)) {
                queryCount++
                val answer = DnsWire.nxDomain(query)
                onResult(DnsResult(answer, DnsPath.BLOCKED, host, 0))
                cb(answer, DnsPath.BLOCKED)
                return
            }
        }
        val hit = cache[key]
        if (hit != null && hit.expiresAt > System.currentTimeMillis()) {
            cacheHits++
            queryCount++
            // The cached bytes still carry the transaction ID of the query that filled the
            // cache. Reusing them verbatim made the system resolver discard the answer
            // ("DNS no answer") whenever the new query had a different random ID.
            val cached = DnsWire.withId(hit.response, query)
            onResult(DnsResult(cached, DnsPath.CACHE, key.substringAfter('|'), 0))
            cb(cached, DnsPath.CACHE)
            return
        }
        queryCount++
        DOH_POOL.execute {
            val normalized = DnsWire.questionsOnly(query) ?: query
            var response: ByteArray? = null
            var path = DnsPath.FAILED
            // 1) DNS-over-TLS (skipped for a custom DoH endpoint: the user chose that provider)
            if (settings.dnsProvider != io.wlanmask.app.config.DnsProvider.CUSTOM &&
                System.currentTimeMillis() > dotDisabledUntil
            ) {
                var attempt = runCatching { dotQuery(normalized) }
                if (attempt.isFailure) {
                    // Idle DoT connections are commonly closed by the server. Drop the
                    // dead socket and retry once right away so this query still gets an
                    // answer from DoT instead of falling through to DoH/UDP.
                    noteDotFailure(attempt.exceptionOrNull())
                    if (dotFailures < 2) {
                        attempt = runCatching { dotQuery(normalized) }
                        if (attempt.isFailure) noteDotFailure(attempt.exceptionOrNull())
                    }
                }
                response = attempt.getOrNull()
                if (response != null) {
                    path = DnsPath.DOT
                    synchronized(dotLock) { dotFailures = 0 }
                }
            }
            // 2) DNS-over-HTTPS
            if (response == null) {
                response = runCatching { doh(normalized) }
                    .onFailure { Logs.w("Dns", "DoH failed: ${it.javaClass.simpleName}: ${it.message}") }
                    .getOrNull()
                if (response != null) path = DnsPath.DOH
            }
            // 3) Opt-in plaintext fallback
            if (response == null && settings.dnsFallback && !settings.usesProxy) {
                response = runCatching { fallback(normalized) }.getOrNull()
                if (response != null) path = DnsPath.FALLBACK
            }

            var finalResponse = response
            if (finalResponse != null && DnsWire.parse(finalResponse) == null) finalResponse = null
            val answer: ByteArray? = finalResponse?.let { bytes ->
                val parsed = DnsWire.parse(bytes)
                val stripped = if (parsed != null && parsed.rcode == 0 && dropAaaa) {
                    DnsWire.stripAaaa(bytes) ?: bytes
                } else {
                    bytes
                }
                rememberAnswers(stripped)
                putCache(key, CacheEntry(stripped, System.currentTimeMillis() + DnsWire.minTtl(stripped) * 1000L))
                stripped
            }
            if (answer == null) failures++
            val result = DnsResult(answer, path, key.substringAfter('|'), System.currentTimeMillis() - started)
            onResult(result)
            cb(result.response, result.path)
        }
    }

    // ---------------------------------------------------------------- transports

    private fun dotHost(): String = when (settings.dnsProvider) {
        io.wlanmask.app.config.DnsProvider.GOOGLE -> "dns.google"
        io.wlanmask.app.config.DnsProvider.QUAD9 -> "dns.quad9.net"
        else -> "one.one.one.one"
    }

    /**
     * Connect by IP (so no system DNS lookup is needed), but present the provider
     * hostname as SNI and verify the certificate against it.
     */
    private fun dotIp(): String = when (settings.dnsProvider) {
        io.wlanmask.app.config.DnsProvider.GOOGLE -> "8.8.8.8"
        io.wlanmask.app.config.DnsProvider.QUAD9 -> "9.9.9.9"
        else -> "1.1.1.1"
    }

    private fun dotQuery(query: ByteArray): ByteArray? {
        synchronized(dotLock) {
            ensureDot()
            val out = dotOut ?: return null
            val input = dotIn ?: return null
            out.writeShort(query.size)
            out.write(query)
            out.flush()
            val len = input.readUnsignedShort()
            if (len !in 12..65535) throw java.io.IOException("bad DoT length $len")
            val reply = ByteArray(len)
            input.readFully(reply)
            return reply
        }
    }

    private fun ensureDot() {
        val existing = dotSocket
        if (existing != null && !existing.isClosed) return
        val host = dotHost()
        val socket = Socket()
        try {
            socket.tcpNoDelay = true
            if (!protectSocket(socket)) throw java.io.IOException("protect failed")
            socket.connect(InetSocketAddress(dotIp(), 853), 6000)
            socket.soTimeout = 6000
            val factory: SSLSocketFactory = SSLContext.getInstance("TLS").apply { init(null, null, null) }.socketFactory
            val ssl = factory.createSocket(socket, host, 853, true) as SSLSocket
            ssl.sslParameters = ssl.sslParameters.apply {
                serverNames = listOf(javax.net.ssl.SNIHostName(host))
                endpointIdentificationAlgorithm = "HTTPS"
            }
            ssl.startHandshake()
            dotSocket = ssl
            dotIn = DataInputStream(ssl.inputStream)
            dotOut = DataOutputStream(ssl.outputStream)
            Logs.i("Dns", "DoT channel established to $host")
        } catch (t: Throwable) {
            runCatching { socket.close() }
            throw t
        }
    }

    /**
     * A DoT server may close an idle TLS connection. The old code kept the dead socket
     * in place, so every later query failed on it. Drop it so the next query reconnects.
     * Only two consecutive failures temporarily disable DoT (DoH takes over meanwhile).
     */
    private fun noteDotFailure(t: Throwable?) {
        synchronized(dotLock) {
            closeDot()
            dotFailures++
            if (dotFailures >= 2) {
                dotDisabledUntil = System.currentTimeMillis() + 60_000
                Logs.w("Dns", "DoT unavailable, falling back to DoH for 60s (${t?.message})")
            } else {
                Logs.d("Dns", "DoT query failed, will reconnect: ${t?.message}")
            }
        }
    }

    private fun closeDot() {
        runCatching { dotSocket?.close() }
        dotSocket = null
        dotIn = null
        dotOut = null
    }

    private fun doh(query: ByteArray): ByteArray? {
        val url = settings.dohUrl
        if (url.isBlank()) return null
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/dns-message")
            .post(query.toRequestBody(media))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                Logs.w("Dns", "DoH HTTP ${resp.code} from $url")
                return null
            }
            val body = resp.body?.bytes() ?: return null
            return if (body.size >= 12) body else null
        }
    }

    private fun fallback(query: ByteArray): ByteArray? {
        for (server in fallbackServers) {
            // A fresh, protected socket per attempt: no shared receive buffer across the
            // four resolver threads and no stale source address after a network change.
            val socket = DatagramSocket()
            try {
                if (!protectDatagram(socket)) throw java.io.IOException("protect failed")
                val addr = InetAddress.getByName(server)
                socket.soTimeout = 2000
                socket.send(DatagramPacket(query, query.size, addr, 53))
                val buf = ByteArray(4096)
                val reply = DatagramPacket(buf, buf.size)
                socket.receive(reply)
                val out = reply.data.copyOfRange(reply.offset, reply.offset + reply.length)
                if (out.size >= 12) return out
            } catch (t: Throwable) {
                Logs.w("Dns", "fallback $server failed: ${t.javaClass.simpleName}: ${t.message}")
            } finally {
                runCatching { socket.close() }
            }
        }
        return null
    }

    private fun rememberAnswers(response: ByteArray) {
        val parsed = DnsWire.parse(response) ?: return
        val q = parsed.questions.firstOrNull() ?: return
        for (a in parsed.answers) {
            when (a.type) {
                1 -> if (a.data.size == 4) {
                    val ip = "${a.data[0].toInt() and 0xFF}.${a.data[1].toInt() and 0xFF}.${a.data[2].toInt() and 0xFF}.${a.data[3].toInt() and 0xFF}"
                    domains.remember(ip, q.name, a.ttl.toInt())
                }
                28 -> if (a.data.size == 16) {
                    runCatching { InetAddress.getByAddress(a.data).hostAddress }
                        .getOrNull()?.let { domains.remember(it, q.name, a.ttl.toInt()) }
                }
            }
        }
    }

    /**
     * Bounded TTL cache: purge expired entries first, then evict oldest-ish entries
     * until the table is back under the cap. Long-running sessions used to grow this
     * map without limit even though every entry expired.
     */
    private fun putCache(key: String, entry: CacheEntry) {
        cache[key] = entry
        if (cache.size <= MAX_CACHE_ENTRIES) return
        val now = System.currentTimeMillis()
        cache.entries.removeIf { it.value.expiresAt <= now }
        if (cache.size <= MAX_CACHE_ENTRIES) return
        val overflow = cache.size - MAX_CACHE_ENTRIES
        cache.keys.asSequence().take(overflow).toList().forEach { cache.remove(it) }
    }

    fun close() {
        synchronized(dotLock) { closeDot() }
        runCatching { client.dispatcher.executorService.shutdown() }
        runCatching { client.connectionPool.evictAll() }
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 1024
        private val DOH_POOL = Executors.newFixedThreadPool(4) { r ->
            Thread(r, "mask-dns").apply { isDaemon = true }
        }
    }
}



