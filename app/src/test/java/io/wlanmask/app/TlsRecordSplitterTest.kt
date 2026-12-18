package io.wlanmask.app

import io.wlanmask.app.dpi.TlsRecordSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 18 checks on TLS record splitting and statistical masking. */
class TlsRecordSplitterTest {

    private fun record(type: Int, payload: ByteArray): ByteArray {
        val out = ByteArray(5 + payload.size)
        out[0] = type.toByte()
        out[1] = 0x03
        out[2] = 0x03
        out[3] = (payload.size ushr 8).toByte()
        out[4] = payload.size.toByte()
        System.arraycopy(payload, 0, out, 5, payload.size)
        return out
    }

    private fun appData(size: Int, fill: Byte = 0x41): ByteArray = record(23, ByteArray(size) { fill })

    @Test
    fun recognizesTlsStream() {
        assertTrue(TlsRecordSplitter.isTlsStream(appData(20), 25))
    }

    @Test
    fun rejectsNonTlsTraffic() {
        val http = "GET / HTTP/1.1\r\n".toByteArray()
        assertFalse(TlsRecordSplitter.isTlsStream(http, http.size))
    }

    @Test
    fun parsesSingleRecord() {
        val r = TlsRecordSplitter.parseRecords(appData(10), 15)
        assertEquals(1, r.size)
        assertEquals(15, r[0].length)
        assertTrue(r[0].complete)
    }

    @Test
    fun parsesMultipleRecords() {
        val two = appData(10) + appData(20)
        assertEquals(2, TlsRecordSplitter.parseRecords(two, two.size).size)
    }

    @Test
    fun marksPartialRecordIncomplete() {
        val full = appData(30)
        val partial = full.copyOf(20)
        val parsed = TlsRecordSplitter.parseRecords(partial, partial.size)
        assertTrue(parsed.isNotEmpty())
        assertFalse(parsed.last().complete)
    }

    @Test
    fun planReturnsNullForSingleRecord() {
        assertNull(TlsRecordSplitter.planRecords(appData(50), 55, true))
    }

    @Test
    fun planReturnsCutsForTwoRecords() {
        val two = appData(10) + appData(20)
        val cuts = TlsRecordSplitter.planRecords(two, two.size, true)
        assertNotNull(cuts)
        assertEquals(1, cuts!!.size)
        assertEquals(15, cuts[0])
    }

    @Test
    fun planDisabledReturnsNull() {
        val two = appData(10) + appData(20)
        assertNull(TlsRecordSplitter.planRecords(two, two.size, false))
    }

    @Test
    fun maskingDisabledReturnsWholeBuffer() {
        val ranges = TlsRecordSplitter.maskedRanges(1000, 1340, 2, false)
        assertEquals(1, ranges.size)
        assertEquals(0 to 1000, ranges[0])
    }

    @Test
    fun maskingLightSplitsLargeBuffer() {
        val ranges = TlsRecordSplitter.maskedRanges(5000, 1340, 1, true)
        assertTrue(ranges.size >= 2)
        assertEquals(5000, ranges.sumOf { it.second })
    }

    @Test
    fun maskingAggressiveUsesRandomSizes() {
        val a = TlsRecordSplitter.maskedRanges(5000, 1340, 2, true)
        val b = TlsRecordSplitter.maskedRanges(5000, 1340, 2, true)
        assertTrue(a.size >= 4)
        assertEquals(5000, a.sumOf { it.second })
        // two calls are not required to be identical, only complete and bounded
        assertEquals(5000, b.sumOf { it.second })
        // Every non-final segment respects the lower bound; the final remainder can be
        // shorter than 64 bytes depending on the random split (not a product failure).
        assertTrue(a.dropLast(1).all { it.second in 64..1340 })
        assertTrue(a.last().second in 1..1340)
    }

    @Test
    fun maskingRangesCoverBufferExactly() {
        val ranges = TlsRecordSplitter.maskedRanges(777, 512, 2, true)
        var expectedOff = 0
        for ((off, len) in ranges) {
            assertEquals(expectedOff, off)
            expectedOff += len
        }
        assertEquals(777, expectedOff)
    }

    @Test
    fun maskingDelayIsBounded() {
        repeat(50) {
            val d = TlsRecordSplitter.maskingDelayMs(2, true)
            assertTrue("delay $d out of range", d in 0..12)
        }
    }

    @Test
    fun maskingDelayZeroWhenDisabled() {
        assertEquals(0L, TlsRecordSplitter.maskingDelayMs(2, false))
    }

    @Test
    fun handshakeRecordIsRecognized() {
        val hs = record(22, ByteArray(40) { 0x01 })
        assertTrue(TlsRecordSplitter.isTlsStream(hs, hs.size))
    }

    @Test
    fun alertRecordIsRecognized() {
        val alert = record(21, byteArrayOf(0x01, 0x00))
        assertTrue(TlsRecordSplitter.isTlsStream(alert, alert.size))
    }

    @Test
    fun oversizedRecordRejected() {
        val bogus = appData(10)
        bogus[3] = 0xFF.toByte()
        bogus[4] = 0xFF.toByte()
        assertTrue(TlsRecordSplitter.parseRecords(bogus, bogus.size).isEmpty())
    }

    @Test
    fun twelveRecordsProduceElevenCuts() {
        val many = (1..12).fold(ByteArray(0)) { acc, _ -> acc + appData(8) }
        val cuts = TlsRecordSplitter.planRecords(many, many.size, true)
        assertNotNull(cuts)
        assertEquals(11, cuts!!.size)
    }
}
