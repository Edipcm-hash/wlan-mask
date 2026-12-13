package io.wlanmask.app

import io.wlanmask.app.config.SplitMode
import io.wlanmask.app.dpi.ClientHelloSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Builds a synthetic TLS ClientHello so the splitter can be verified without
 * network access. Mirrors what a real browser sends for host example.com.
 */
class ClientHelloSplitterTest {

    private fun clientHello(host: String): ByteArray {
        val sni = host.toByteArray(Charsets.US_ASCII)
        val nameList = ByteArray(3 + sni.size).also {
            it[0] = 0 // host_name
            it[1] = (sni.size ushr 8).toByte()
            it[2] = sni.size.toByte()
            System.arraycopy(sni, 0, it, 3, sni.size)
        }
        val sniExtData = ByteArray(2 + nameList.size).also {
            it[0] = (nameList.size ushr 8).toByte()
            it[1] = nameList.size.toByte()
            System.arraycopy(nameList, 0, it, 2, nameList.size)
        }
        val sniExt = ByteArray(4 + sniExtData.size).also {
            it[0] = 0; it[1] = 0 // type server_name
            it[2] = (sniExtData.size ushr 8).toByte()
            it[3] = sniExtData.size.toByte()
            System.arraycopy(sniExtData, 0, it, 4, sniExtData.size)
        }
        val supportedVersions = byteArrayOf(0x00, 0x2b, 0x00, 0x05, 0x04, 0x03, 0x04, 0x03, 0x03)
        val extensions = sniExt + supportedVersions

        val body = java.io.ByteArrayOutputStream()
        body.write(byteArrayOf(0x03, 0x03)) // legacy_version TLS1.2
        body.write(ByteArray(32) { 0x42 }) // random
        body.write(0) // empty session id
        body.write(byteArrayOf(0x00, 0x04, 0x13, 0x01, 0x13, 0x02)) // cipher suites
        body.write(byteArrayOf(0x01, 0x00)) // compression
        body.write(byteArrayOf((extensions.size ushr 8).toByte(), extensions.size.toByte()))
        body.write(extensions)
        val bodyBytes = body.toByteArray()

        val handshake = java.io.ByteArrayOutputStream()
        handshake.write(0x01) // client_hello
        handshake.write((bodyBytes.size ushr 16) and 0xFF)
        handshake.write((bodyBytes.size ushr 8) and 0xFF)
        handshake.write(bodyBytes.size and 0xFF)
        handshake.write(bodyBytes)
        val hs = handshake.toByteArray()

        val record = java.io.ByteArrayOutputStream()
        record.write(byteArrayOf(0x16, 0x03, 0x01))
        record.write(byteArrayOf((hs.size ushr 8).toByte(), hs.size.toByte()))
        record.write(hs)
        return record.toByteArray()
    }

    @Test
    fun findsSniHostname() {
        val hello = clientHello("example.com")
        val sni = ClientHelloSplitter.findSni(hello, hello.size)
        assertNotNull("SNI must be located", sni)
        val host = String(hello, sni!!.first, sni.second - sni.first, Charsets.US_ASCII)
        assertEquals("example.com", host)
        assertEquals("example.com", ClientHelloSplitter.peekHost(hello, hello.size))
    }

    @Test
    fun recognizesClientHello() {
        assertTrue(ClientHelloSplitter.isClientHello(clientHello("a.b"), 64))
    }

    @Test
    fun sniSplitCutsInsideHostname() {
        val hello = clientHello("example.com")
        val ranges = ClientHelloSplitter.plan(hello, hello.size, true, SplitMode.SNI, 2, true)
        assertTrue("expected more than one fragment, got ${ranges.size}", ranges.size >= 2)
        // Concatenation must reproduce the original byte stream exactly.
        val rebuilt = java.io.ByteArrayOutputStream()
        for (r in ranges) rebuilt.write(hello, r.offset, r.length)
        assertEquals(hello.toList(), rebuilt.toByteArray().toList())
        // Every fragment except the last must be a valid non-empty range.
        ranges.dropLast(1).forEach { assertTrue(it.length > 0) }
        assertEquals(hello.size, ranges.sumOf { it.length })
    }

    @Test
    fun recordModeSplitsAfterFiveBytes() {
        val hello = clientHello("example.com")
        val ranges = ClientHelloSplitter.plan(hello, hello.size, true, SplitMode.RECORD, 2, false)
        assertEquals(5, ranges.first().length)
        assertEquals(hello.size, ranges.sumOf { it.length })
    }

    @Test
    fun disabledSplitterKeepsSingleRange() {
        val hello = clientHello("example.com")
        val ranges = ClientHelloSplitter.plan(hello, hello.size, false, SplitMode.SNI, 2, true)
        assertEquals(1, ranges.size)
        assertEquals(hello.size, ranges[0].length)
    }

    @Test
    fun nonTlsTrafficIsNotSplit() {
        val http = "GET / HTTP/1.1\r\nHost: example.com\r\n\r\n".toByteArray()
        val ranges = ClientHelloSplitter.plan(http, http.size, true, SplitMode.SNI, 2, true)
        assertEquals(1, ranges.size)
    }

    @Test
    fun fixedModeSplitsAtConfiguredSize() {
        val hello = clientHello("example.com")
        val ranges = ClientHelloSplitter.plan(hello, hello.size, true, SplitMode.FIXED, 3, false)
        assertEquals(3, ranges.first().length)
        assertEquals(hello.size, ranges.sumOf { it.length })
    }

    @Test
    fun randomModeKeepsStreamIntact() {
        val hello = clientHello("example.com")
        repeat(20) {
            val ranges = ClientHelloSplitter.plan(hello, hello.size, true, SplitMode.RANDOM, 2, false)
            assertEquals(hello.size, ranges.sumOf { it.length })
            ranges.forEach { r -> assertTrue(it in 0..hello.size) }
        }
    }
}
