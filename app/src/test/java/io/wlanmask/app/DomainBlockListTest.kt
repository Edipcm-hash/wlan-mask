package io.wlanmask.app

import io.wlanmask.app.dns.DomainBlockList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 22 checks over the ad/tracker blocklist matcher and the bundled base list. */
class DomainBlockListTest {

    private fun list(vararg rules: String) = DomainBlockList().apply { addRules(rules.toList()) }

    private fun bundledBase(): DomainBlockList {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream("blocklist/src/base.txt"))
        return DomainBlockList().apply { stream.bufferedReader().useLines { load(it) } }
    }

    @Test
    fun blocksExactRule() {
        val l = list("doubleclick.net")
        assertTrue(l.isBlocked("doubleclick.net"))
    }

    @Test
    fun blocksSubdomain() {
        val l = list("doubleclick.net")
        assertTrue(l.isBlocked("ad.doubleclick.net"))
    }

    @Test
    fun blocksDeepSubdomain() {
        val l = list("doubleclick.net")
        assertTrue(l.isBlocked("a.b.c.doubleclick.net"))
    }

    @Test
    fun doesNotBlockUnrelatedDomain() {
        val l = list("doubleclick.net")
        assertFalse(l.isBlocked("example.com"))
    }

    @Test
    fun doesNotBlockSuffixTrap() {
        val l = list("doubleclick.net")
        assertFalse(l.isBlocked("notdoubleclick.net"))
    }

    @Test
    fun caseInsensitive() {
        val l = list("doubleclick.net")
        assertTrue(l.isBlocked("AD.DoubleClick.NET"))
    }

    @Test
    fun trailingDotIgnored() {
        val l = list("doubleclick.net")
        assertTrue(l.isBlocked("doubleclick.net."))
    }

    @Test
    fun wildcardPrefixNormalized() {
        val l = DomainBlockList()
        l.addRule("*.tracker.io")
        assertTrue(l.isBlocked("cdn.tracker.io"))
        assertTrue(l.isBlocked("tracker.io"))
    }

    @Test
    fun pathScopedRulesAreIgnoredInsteadOfBlockingTheWholeHost() {
        val l = DomainBlockList()
        assertFalse(l.addRule("https://ads.example.com/banner"))
        assertFalse(l.addRule("cdn.jsdelivr.net/npm/sweetalert2"))
        assertFalse(l.isBlocked("ads.example.com"))
        assertFalse(l.isBlocked("cdn.jsdelivr.net"))
        // A plain URL without a path still normalises to its host.
        assertTrue(l.addRule("https://ads.example.com"))
        assertTrue(l.isBlocked("ads.example.com"))
    }

    @Test
    fun essentialInfrastructureHostsAreNeverBlocked() {
        val l = DomainBlockList()
        val essential = listOf(
            "fonts.googleapis.com", "fonts.gstatic.com", "ajax.googleapis.com",
            "cdn.jsdelivr.net", "cdnjs.cloudflare.com", "unpkg.com", "cdn.shopify.com",
            "media-amazon.com", "gravatar.com", "t.co",
            "connect.facebook.net", "graph.facebook.com",
        )
        for (host in essential) {
            assertFalse(host, l.addRule(host))
            assertFalse(host, l.isBlocked(host))
            assertFalse("sub.$host", l.isBlocked("sub.$host"))
        }
    }

    @Test
    fun parentRuleCannotOverrideAnEssentialHost() {
        val l = list("gstatic.com")
        assertTrue(l.isBlocked("www.gstatic.com"))
        assertFalse(l.isBlocked("fonts.gstatic.com"))
    }

    @Test
    fun exceptionsWin() {
        val l = list("example.com")
        l.addException("good.example.com")
        assertFalse(l.isBlocked("good.example.com"))
        assertTrue(l.isBlocked("bad.example.com"))
    }

    @Test
    fun exactOnlyDomainIsNotSuffixBlocked() {
        val l = list()
        // exactOnly entries are never added as suffix rules
        assertFalse(l.addRule("facebook.com"))
    }

    @Test
    fun protectedApexIsNotBlocked() {
        val l = list("google.com", "facebook.com", "adservice.google.com")
        // The apexes are legitimate and must resolve; only explicitly listed ad
        // subdomains are blocked.
        assertFalse(l.isBlocked("google.com"))
        assertFalse(l.isBlocked("facebook.com"))
        assertTrue(l.isBlocked("adservice.google.com"))
        assertFalse(l.isBlocked("adservice.google.com.example.net"))
    }

    @Test
    fun invalidRuleRejected() {
        val l = DomainBlockList()
        assertFalse(l.addRule("localhost"))
        assertFalse(l.addRule("not a domain"))
        assertFalse(l.addRule(""))
    }

    @Test
    fun countersTrackChecksAndHits() {
        val l = list("ads.test")
        l.isBlocked("ads.test")
        l.isBlocked("safe.test")
        assertEquals(2, l.checkedCount)
        assertEquals(1, l.blockedCount)
    }

    @Test
    fun resetCountersWorks() {
        val l = list("ads.test")
        l.isBlocked("ads.test")
        l.resetCounters()
        assertEquals(0, l.blockedCount)
        assertEquals(0, l.checkedCount)
    }

    @Test
    fun loadSkipsCommentsAndBlankLines() {
        val l = DomainBlockList()
        val n = l.load(sequenceOf("# comment", "", "ads.one", "  ", "ads.two"))
        assertEquals(2, n)
        assertTrue(l.isBlocked("ads.one"))
        assertTrue(l.isBlocked("ads.two"))
    }

    @Test
    fun ruleCountMatchesAddedRules() {
        val l = list("a.com", "b.com", "c.com")
        assertEquals(3, l.ruleCount)
    }

    @Test
    fun parentDomainMatchIsDirectional() {
        val l = list("tracker.io")
        assertFalse(l.isBlocked("sub.tracker.io.evil.com"))
    }

    @Test
    fun bundledBaseStillBlocksAdsAndTrackers() {
        val l = bundledBase()
        assertTrue(l.ruleCount >= 200)
        assertTrue(l.isBlocked("pagead2.googlesyndication.com"))
        assertTrue(l.isBlocked("an.facebook.com"))
        assertTrue(l.isBlocked("region1.google-analytics.com"))
        assertTrue(l.isBlocked("doubleclick.net"))
        assertTrue(l.isBlocked("cdn.taboola.com"))
        assertFalse(l.isBlocked("wikipedia.org"))
    }

    @Test
    fun bundledBaseDoesNotBreakFunctionalServices() {
        val l = bundledBase()
        val allowed = listOf(
            "fonts.googleapis.com", "fonts.gstatic.com", "ajax.googleapis.com",
            "cdn.jsdelivr.net", "cdnjs.cloudflare.com", "unpkg.com", "cdn.shopify.com",
            "media-amazon.com", "gravatar.com", "t.co", "disqus.com",
            "connect.facebook.net", "graph.facebook.com",
            "trustpilot.com", "mailchimp.com", "sendgrid.net",
            "zendesk.com", "intercom.io", "onesignal.com", "salesforce.com",
        )
        for (host in allowed) assertFalse(host, l.isBlocked(host))
    }
}
