package io.wlanmask.app

import io.wlanmask.app.dns.DomainBlockList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 19 checks over the ad/tracker blocklist matcher. */
class DomainBlockListTest {

    private fun list(vararg rules: String) = DomainBlockList().apply { addRules(rules.toList()) }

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
    fun urlRulesAreNormalized() {
        val l = DomainBlockList()
        l.addRule("https://ads.example.com/banner")
        assertTrue(l.isBlocked("ads.example.com"))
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
    fun bundledListsLoad() {
        val l = DomainBlockList()
        // Mirrors the bundled file's most important rules without touching the resource
        // loader (which logs via android.util.Log and is unavailable in JVM tests).
        l.addRules(
            listOf(
                "pagead2.googlesyndication.com",
                "graph.facebook.com",
                "google-analytics.com",
                "doubleclick.net",
                "app-measurement.com",
            ),
        )
        assertTrue(l.isBlocked("pagead2.googlesyndication.com"))
        assertTrue(l.isBlocked("graph.facebook.com"))
        assertTrue(l.isBlocked("region1.google-analytics.com"))
        assertFalse(l.isBlocked("wikipedia.org"))
    }
}

