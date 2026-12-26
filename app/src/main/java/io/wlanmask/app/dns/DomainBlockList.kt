package io.wlanmask.app.dns

import io.wlanmask.app.Logs
import java.util.concurrent.atomic.AtomicLong

/**
 * Suffix-matching domain blocklist.
 *
 * Rules block the domain itself and every subdomain ("doubleclick.net" blocks
 * "ad.doubleclick.net"). A small protected set (google.com, facebook.com, ...)
 * must never become a suffix rule: those apexes are legitimate, only explicitly
 * listed ad subdomains such as adservice.google.com may be blocked.
 */
class DomainBlockList(
    private val protectedApex: Set<String> = DEFAULT_PROTECTED_APEX,
    private val essential: Set<String> = DEFAULT_ESSENTIAL_HOSTS,
) {
    private val rules = HashSet<String>(4096)
    private val exceptions = HashSet<String>(256)
    private val hits = AtomicLong(0)
    private val checked = AtomicLong(0)

    val blockedCount: Long get() = hits.get()
    val checkedCount: Long get() = checked.get()
    val ruleCount: Int get() = rules.size

    fun addRule(domain: String): Boolean {
        val d = normalize(domain) ?: return false
        if (d in protectedApex || d in essential) return false
        return rules.add(d)
    }

    fun addRules(domains: Iterable<String>): Int {
        var added = 0
        for (d in domains) if (addRule(d)) added++
        return added
    }

    fun addException(domain: String) {
        normalize(domain)?.let { exceptions.add(it) }
    }

    /** True when [host] (or any parent domain) is on the blocklist. */
    fun isBlocked(host: String): Boolean {
        val h = normalize(host ?: return false) ?: return false
        checked.incrementAndGet()
        var idx = h.length
        // Walk suffixes: a.b.c -> a.b.c, b.c, c
        var labelEnd = h.length
        var depth = 0
        var current = h
        while (true) {
            if (current in exceptions || current in essential) return false
            // Never block an apex from DEFAULT_PROTECTED_APEX: being in that set only
            // prevents it from becoming a suffix rule, it is not a block rule itself.
            if (current in rules) {
                hits.incrementAndGet()
                return true
            }
            val dot = current.indexOf('.')
            if (dot < 0) break
            current = current.substring(dot + 1)
            depth++
            if (depth > 8) break
        }
        return false
    }

    fun load(lines: Sequence<String>, aggressive: Boolean = false): Int {
        var n = 0
        for (raw in lines) {
            val line = raw.substringBefore('#').trim()
            if (line.isEmpty()) continue
            if (aggressive.not() && line.startsWith("!")) continue
            if (addRule(line.trimStart('!'))) n++
        }
        return n
    }

    private fun normalize(raw: String): String? {
        var d = raw.trim().lowercase().trimEnd('.')
        if (d.startsWith("*.")) d = d.substring(2)
        if (d.startsWith("http://")) d = d.removePrefix("http://")
        if (d.startsWith("https://")) d = d.removePrefix("https://")
        // DNS can only match whole names. A path-scoped rule such as
        // "cdn.example.com/sdk.js" must NOT be widened to the whole host: that turns a
        // narrow annoyance rule into a CDN-wide outage. Reject it instead.
        if (d.any { it == '/' || it == '?' || it == '#' }) return null
        if (d.isEmpty() || d.length > 253) return null
        if (d == "localhost" || d == "localhost.localdomain") return null
        if (d.any { it.isWhitespace() }) return null
        if (!d.contains('.')) return null
        if (d.none { it.isLetter() }) return null
        return d
    }

    fun resetCounters() {
        hits.set(0)
        checked.set(0)
    }

    /** Loads the bundled lists. Called once when the tunnel starts. */
    fun loadBundled(aggressive: Boolean) {
        val classLoader = javaClass.classLoader ?: return
        val base = classLoader.getResourceAsStream("blocklist/src/base.txt")
        if (base != null) {
            val n = base.bufferedReader().useLines { load(it, aggressive) }
            Logs.i("Ads", "blocklist loaded: $n base rules")
        }
        if (aggressive) {
            val extra = classLoader.getResourceAsStream("blocklist/src/aggressive.txt")
            if (extra != null) {
                val n = extra.bufferedReader().useLines { load(it, true) }
                Logs.i("Ads", "blocklist loaded: $n aggressive rules")
            }
        }
    }

    companion object {
        val DEFAULT_PROTECTED_APEX: Set<String> = setOf(
            "facebook.com", "instagram.com", "linkedin.com", "twitter.com", "x.com",
            "tiktok.com", "reddit.com", "google.com", "youtube.com", "amazon.com",
            "whatsapp.com", "snapchat.com", "pinterest.com", "spotify.com",
            "microsoft.com", "apple.com", "netflix.com", "paypal.com", "ebay.com",
        )

        /**
         * Shared infrastructure that millions of unrelated sites depend on. Blocking
         * these at DNS level breaks styling, scripts, login buttons, product images or
         * links rather than removing an advertisement, so they are never blockable.
         */
        val DEFAULT_ESSENTIAL_HOSTS: Set<String> = setOf(
            "fonts.googleapis.com", "fonts.gstatic.com", "ajax.googleapis.com",
            "cdn.jsdelivr.net", "cdnjs.cloudflare.com", "unpkg.com", "cdn.shopify.com",
            "gravatar.com", "t.co", "media-amazon.com",
            "connect.facebook.net", "graph.facebook.com", "business.facebook.com",
        )
    }
}
