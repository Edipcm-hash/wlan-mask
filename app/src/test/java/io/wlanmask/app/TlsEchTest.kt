package io.wlanmask.app

import io.wlanmask.app.dpi.ClientHelloSplitter
import io.wlanmask.app.dpi.TlsEch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 12 checks on Encrypted Client Hello detection and extension injection. */
class TlsEchTest {

    private fun hello(withEch: Boolean, host: String = "example.com"): ByteArray {
        val sni = host.toByteArray(Charsets.US_ASCII)
        val nameList = byteArrayOf(0, (sni.size ushr 8).toByte(), sni.size.toByte()) + sni
        val sniExtData = byteArrayOf((nameList.size ushr 8).toByte(), nameList.size.toByte()) + nameList
        var ext = byteArrayOf(0, 0, (sniExtData.size ushr 8).toByte(), sniExtData.size.toByte()) + sniExtData
        if (withEch) {
            val body = ByteArray(40) { 0x07 }
            ext += byteArrayOf(0xFE.toByte(), 0x0D, (body.size ushr 8).toByte(), body.size.toByte()) + body
        }
        val body = java.io.ByteArrayOutputStream()
        body.write(byteArrayOf(0x03, 0x03))
        body.write(ByteArray(32) { 0x42 })
        body.write(0)
        body.write(byteArrayOf(0x00, 0x04, 0x13, 0x01, 0x13, 0x02))
        body.write(byteArrayOf(0x01, 0x00))
        body.write(byteArrayOf((ext.size ushr 8).toByte(), ext.size.toByte()))
        body.write(ext)
        val b = body.toByteArray()
        val hs = java.io.ByteArrayOutputStream()
        hs.write(0x01)
        hs.write((b.size ushr 16) and 0xFF)
        hs.write((b.size ushr 8) and 0xFF)
        hs.write(b.size and 0xFF)
        hs.write(b)
        val hsb = hs.toByteArray()
        return java.io.ByteArrayOutputStream().apply {
            write(byteArrayOf(0x16, 0x03, 0x01))
            write((hsb.size ushr 8).toByte().toInt())
            write(hsb.size.toByte().toInt())
            write(hsb)
        }.toByteArray()
    }

    @Test
    fun detectsMissingEch() {
        val h = hello(withEch = false)
        val d = TlsEch.detect(h, h.size)
        assertNotNull(d)
        assertFalse(d!!.hasEch)
        assertTrue(d.hasSni)
    }

    @Test
    fun detectsPresentEch() {
        val h = hello(withEch = true)
        val d = TlsEch.detect(h, h.size)
        assertNotNull(d)
        assertTrue(d!!.hasEch)
        assertTrue(d.echOffset > 0)
    }

    @Test
    fun nonClientHelloReturnsNull() {
        val http = "POST / HTTP/1.1\r\n".toByteArray()
        assertNull(TlsEch.detect(http, http.size))
    }

    @Test
    fun invalidConfigRejected() {
        assertNull(TlsEch.validConfig("short"))
        assertNull(TlsEch.validConfig("!!!not-base64!!!"))
    }

    @Test
    fun validConfigDecodes() {
        val raw = ByteArray(32) { 0x11 }
        val b64 = java.util.Base64.getEncoder().encodeToString(raw)
        val decoded = TlsEch.validConfig(b64)
        assertNotNull(decoded)
        assertEquals(32, decoded!!.size)
    }

    @Test
    fun injectAddsEchExtension() {
        val h = hello(withEch = false)
        val out = TlsEch.injectOuterEch(h, h.size, ByteArray(32))
        assertNotNull(out)
        val d = TlsEch.detect(out!!, out.size)
        assertNotNull(d)
        assertTrue(d!!.hasEch)
    }

    @Test
    fun injectKeepsSni() {
        val h = hello(withEch = false)
        val out = TlsEch.injectOuterEch(h, h.size, ByteArray(32))!!
        assertEquals("example.com", ClientHelloSplitter.peekHost(out, out.size))
    }

    @Test
    fun injectGrowsRecordLength() {
        val h = hello(withEch = false)
        val oldLen = ((h[3].toInt() and 0xFF) shl 8) or (h[4].toInt() and 0xFF)
        val out = TlsEch.injectOuterEch(h, h.size, ByteArray(32))!!
        val newLen = ((out[3].toInt() and 0xFF) shl 8) or (out[4].toInt() and 0xFF)
        assertTrue(newLen > oldLen)
    }

    @Test
    fun injectRefusesWhenEchPresent() {
        val h = hello(withEch = true)
        assertNull(TlsEch.injectOuterEch(h, h.size, ByteArray(32)))
    }

    @Test
    fun injectProducesSplittableHello() {
        val h = hello(withEch = false)
        val out = TlsEch.injectOuterEch(h, h.size, ByteArray(32))!!
        assertTrue(ClientHelloSplitter.isClientHello(out, out.size))
        assertTrue(ClientHelloSplitter.plan(out, out.size, true, io.wlanmask.app.config.SplitMode.SNI, 2, true).size > 1)
    }

    @Test
    fun injectedLengthMatchesBuffer() {
        val h = hello(withEch = false)
        val out = TlsEch.injectOuterEch(h, h.size, ByteArray(32))!!
        val recLen = ((out[3].toInt() and 0xFF) shl 8) or (out[4].toInt() and 0xFF)
        assertEquals(out.size - 5, recLen)
    }

    @Test
    fun injectedHandshakeLengthUpdates() {
        val h = hello(withEch = false)
        val out = TlsEch.injectOuterEch(h, h.size, ByteArray(32))!!
        val hsLen = ((out[6].toInt() and 0xFF) shl 16) or ((out[7].toInt() and 0xFF) shl 8) or (out[8].toInt() and 0xFF)
        assertEquals(out.size - 9, hsLen)
    }
}
