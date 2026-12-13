package io.wlanmask.app.config

/** Where TCP flows are ultimately delivered. */
enum class ProfileType { DIRECT, SOCKS5, HTTP_CONNECT }

/** How the first bytes of a TLS ClientHello are re-segmented on the wire. */
enum class SplitMode { SNI, RECORD, FIXED, RANDOM }

enum class DnsProvider(val label: String, val dohUrl: String) {
    CLOUDFLARE("Cloudflare", "https://cloudflare-dns.com/dns-query"),
    GOOGLE("Google", "https://dns.google/dns-query"),
    QUAD9("Quad9", "https://dns.quad9.net/dns-query"),
    CUSTOM("Custom", ""),
}

/**
 * Immutable snapshot of everything the tunnel needs. Passed from the UI to the
 * service through intent extras so the running tunnel never reads mutable state.
 */
data class TunnelSettings(
    val profileType: ProfileType = ProfileType.DIRECT,
    val host: String = "",
    val port: Int = 1080,
    val username: String = "",
    val password: String = "",

    val dpiEvasionEnabled: Boolean = true,
    val splitMode: SplitMode = SplitMode.SNI,
    val fragmentSize: Int = 2,
    val fragmentDelayMs: Int = 0,
    val sniObfuscate: Boolean = true,

    val dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
    val customDohUrl: String = "",
    val dnsFallback: Boolean = true,

    val blockUdp: Boolean = true,
    val allowLan: Boolean = true,
    val killSwitch: Boolean = true,
    val autoStart: Boolean = false,
    val ipv6Enabled: Boolean = true,
    val pinnedApps: Set<String> = emptySet(),

    // --- ad blocking -----------------------------------------------------
    val adBlockEnabled: Boolean = true,
    val paranoidBlocking: Boolean = false,
    val adBlockWhitelist: Set<String> = emptySet(),

    // --- torrent / throughput tuning ------------------------------------
    val torrentBoost: Boolean = true,
    val largeSocketBuffers: Boolean = true,

    // --- UDP / QUIC ------------------------------------------------------
    /** Carry non-DNS UDP (QUIC/HTTP3, WebRTC, DHT) through the tunnel. */
    val quicEnabled: Boolean = true,

    /**
     * Emergency fallback: only DNS is routed into the VPN. Internet traffic stays on the
     * normal network, so the device keeps working even if the userspace TCP stack cannot
     * deliver replies on a particular OEM kernel. Ad blocking and encrypted DNS remain.
     */
    val dnsOnlyMode: Boolean = false,

    // --- ECH / record splitting / obfuscation ---------------------------
    /** Also split TLS 1.3 application-data records, not just the ClientHello. */
    val splitTlsRecords: Boolean = true,
    /** Randomise TCP segment sizes and inter-segment timing. */
    val trafficMasking: Boolean = true,
    /** 0 = off, 1 = light, 2 = aggressive. */
    val maskingLevel: Int = 1,

    // --- app lock / privacy ---------------------------------------------
    val pinEnabled: Boolean = false,
    val pinSalt: String = "",
    val pinHash: String = "",
    val biometricUnlock: Boolean = false,
    val showPublicIp: Boolean = true,
    val liveLog: Boolean = true,
) {
    val dohUrl: String
        get() = if (dnsProvider == DnsProvider.CUSTOM) customDohUrl.trim() else dnsProvider.dohUrl

    val usesProxy: Boolean get() = profileType != ProfileType.DIRECT

    fun validate(): String? {
        if (usesProxy) {
            if (host.isBlank()) return "host_required"
            if (port !in 1..65535) return "port_invalid"
        }
        if (dnsProvider == DnsProvider.CUSTOM) {
            val u = customDohUrl.trim()
            if (!u.startsWith("https://")) return "doh_url"
        }
        return null
    }

    fun normalized(): TunnelSettings {
        var s = this
        if (s.dpiEvasionEnabled.not()) s = s.copy(fragmentDelayMs = 0)
        s = s.copy(
            fragmentSize = s.fragmentSize.coerceIn(1, 64),
            fragmentDelayMs = s.fragmentDelayMs.coerceIn(0, 250),
            port = s.port.coerceIn(1, 65535),
            host = s.host.trim(),
            customDohUrl = s.customDohUrl.trim(),
            adBlockWhitelist = s.adBlockWhitelist.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet(),
            maskingLevel = s.maskingLevel.coerceIn(0, 2),
        )
        return s
    }

    /** Stable short description used in the notification and UI. */
    fun summary(): String = buildString {
        append(profileType.name)
        if (usesProxy) append(" · ").append(host).append(':').append(port)
        if (dpiEvasionEnabled) append(" · ").append(splitMode.name)
        append(" · ").append(dnsProvider.name)
    }
}
