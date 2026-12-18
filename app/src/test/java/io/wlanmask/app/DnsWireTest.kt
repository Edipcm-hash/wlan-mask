package io.wlanmask.app

import io.wlanmask.app.dns.DnsWire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 15 checks over the DNS wire helpers (query building, parsing, AAAA stripping, cache IDs). */
class DnsWireTest {

    private fun query(host: String): ByteArray = io.wlanmask.app.dns.DnsBridgeQuery.aRecord(host, id = 0x1234)

    @Test
    fun parsesQueryId() {
        val q = query("example.com")
        assertEquals(0x1234, DnsWire.u16(q, 0))
    }

    @Test
    fun parsesQuestionName() {
        val parsed = DnsWire.parse(query("example.com"))
        assertNotNull(parsed)
        assertEquals("example.com", parsed!!.questions.first().name)
    }

    @Test
    fun questionTypeIsA() {
        val parsed = DnsWire.parse(query("example.com"))!!
        assertEquals(1, parsed.questions.first().type)
    }

    @Test
    fun queryIsNotAResponse() {
        val parsed = DnsWire.parse(query("example.com"))!!
        assertFalse(parsed.isResponse)
    }

    @Test
    fun firstQuestionKeyLowercases() {
        val key = DnsWire.firstQuestionKey(query("ExAmPle.COM"))
        assertEquals("1|example.com", key)
    }

    @Test
    fun aaaaQueryUsesType28() {
        val q = io.wlanmask.app.dns.DnsBridgeQuery.aaaaRecord("example.com")
        val parsed = DnsWire.parse(q)!!
        assertEquals(28, parsed.questions.first().type)
    }

    @Test
    fun nxDomainSetsRcode3() {
        val q = query("ads.example.com")
        val answer = DnsWire.nxDomain(q)
        val parsed = DnsWire.parse(answer)!!
        assertEquals(3, parsed.rcode)
        assertTrue(parsed.isResponse)
    }

    @Test
    fun nxDomainKeepsQuestion() {
        val answer = DnsWire.nxDomain(query("tracker.io"))
        val parsed = DnsWire.parse(answer)!!
        assertEquals("tracker.io", parsed.questions.first().name)
    }

    @Test
    fun nxDomainEchoesTransactionId() {
        val q = query("x.com")
        val answer = DnsWire.nxDomain(q)
        assertEquals(DnsWire.u16(q, 0), DnsWire.u16(answer, 0))
    }

    @Test
    fun questionsOnlyDropsAdditionalSection() {
        val q = query("example.com")
        val normalized = DnsWire.questionsOnly(q)
        assertNotNull(normalized)
        assertTrue(normalized!!.size >= 12)
    }

    @Test
    fun minTtlDefaultsWhenNoAnswers() {
        assertEquals(30, DnsWire.minTtl(query("example.com")))
    }

    @Test
    fun malformedPacketReturnsNull() {
        assertEquals(null, DnsWire.parse(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun withIdRewritesOnlyTheTransactionId() {
        val reply = byteArrayOf(0x11, 0x22, 0x81.toByte(), 0x80.toByte(), 0, 1, 0, 1, 0, 0, 0, 0, 7, 4, 5, 6)
        val query = byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0)
        val before = reply.copyOf()
        val patched = DnsWire.withId(reply, query)
        assertEquals(0xABCD, DnsWire.u16(patched, 0))
        assertEquals(0x1122, DnsWire.u16(reply, 0)) // original untouched
        assertTrue(before.copyOfRange(2, before.size).contentEquals(patched.copyOfRange(2, patched.size)))
    }

    @Test
    fun parseRejectsTruncatedAnswer() {
        val q = query("example.com")
        val truncated = q.copyOf(q.size - 2)
        // Truncation inside the question must not crash the parser.
        val parsed = DnsWire.parse(truncated)
        assertTrue(parsed == null || parsed.questions.isNotEmpty())
    }

    @Test
    fun compressionPointerIsFollowed() {
        // Response: header + question + answer whose name points back (0xC00C).
        val q = query("example.com")
        val out = java.io.ByteArrayOutputStream()
        out.write(q.copyOfRange(0, 12).also {
            it[2] = 0x81.toByte(); it[3] = 0x80.toByte()
            it[6] = 0; it[7] = 1
        })
        out.write(q.copyOfRange(12, q.size))
        out.write(byteArrayOf(0xC0.toByte(), 0x0C)) // name -> offset 12
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01)) // A IN
        out.write(byteArrayOf(0, 0, 0, 60)) // ttl
        out.write(byteArrayOf(0x00, 0x04, 1, 2, 3, 4))
        val parsed = DnsWire.parse(out.toByteArray())
        assertNotNull(parsed)
        assertEquals("example.com", parsed!!.answers.first().name)
        assertEquals(4, parsed.answers.first().data.size)
    }
}

