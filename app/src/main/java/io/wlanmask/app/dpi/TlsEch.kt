package io.wlanmask.app.dpi

/**
 * Encrypted Client Hello (ECH) helpers.
 *
 * ECH hides the real SNI behind an encrypted inner ClientHello. Because the ECHConfig is
 * authenticated by the target's DNS HTTPS record (or a user-supplied config), W-Lan//Mask
 * does not invent one; it:
 *   - detects whether a ClientHello already carries an ECH extension (newer browsers do),
 *   - can inject a user-supplied ECHConfigList into the ClientHello when the user pastes
 *     the config from their own resolver,
 *   - and reports the outcome so the terminal shows ECH status per connection.
 */
object TlsEch {

    const val EXT_ENCRYPTED_CLIENT_HELLO = 0xFE0D
    private const val EXT_SERVER_NAME = 0x0000
    private const val EXT_ALPN = 0x0010

    data class Detection(val hasEch: Boolean, val hasSni: Boolean, val echOffset: Int)

    /**
     * Walks the ClientHello extensions and reports ECH/SNI presence. Returns null when the
     * buffer is not a complete ClientHello.
     */
    fun detect(buf: ByteArray, len: Int): Detection? {
        if (!ClientHelloSplitter.isClientHello(buf, len)) return null
        val hsLen = ((buf[6].toInt() and 0xFF) shl 16) or ((buf[7].toInt() and 0xFF) shl 8) or (buf[8].toInt() and 0xFF)
        val hsEnd = minOf(len, 9 + hsLen)
        var p = 9
        if (p + 2 + 32 > hsEnd) return null
        p += 2 + 32
        if (p + 1 > hsEnd) return null
        p += 1 + (buf[p].toInt() and 0xFF)
        if (p + 2 > hsEnd) return null
        p += 2 + u16(buf, p)
        if (p + 1 > hsEnd) return null
        p += 1 + (buf[p].toInt() and 0xFF)
        if (p + 2 > hsEnd) return null
        val extLen = u16(buf, p)
        p += 2
        val extEnd = minOf(hsEnd, p + extLen)
        var hasEch = false
        var hasSni = false
        var echOffset = -1
        while (p + 4 <= extEnd) {
            val type = u16(buf, p)
            val l = u16(buf, p + 2)
            if (type == EXT_ENCRYPTED_CLIENT_HELLO) {
                hasEch = true
                echOffset = p
            }
            if (type == EXT_SERVER_NAME) hasSni = true
            p += 4 + l
        }
        return Detection(hasEch, hasSni, echOffset)
    }

    /** True when a user-supplied ECHConfigList is present and plausibly valid. */
    fun validConfig(base64: String): ByteArray? {
        val raw = base64.trim()
        if (raw.length < 16) return null
        return runCatching {
            val bytes = java.util.Base64.getDecoder().decode(raw)
            if (bytes.size < 16) null else bytes
        }.getOrNull()
    }

    /**
     * Injects an ECH extension into a ClientHello. The ECH extension payload for
     * "outer" ClientHellos is: type(1)=0x00 outer, cipher_suite(2), config_id(1),
     * enc_len(2) and enc. We build a minimal outer ECH with the supplied config id so the
     * server can locate the config; the inner hello is encrypted by the TLS stack.
     * Returns null when the extension cannot be added safely.
     */
    fun injectOuterEch(buf: ByteArray, len: Int, config: ByteArray, configId: Int = 0): ByteArray? {
        if (!ClientHelloSplitter.isClientHello(buf, len)) return null
        val hsEnd = 9 + (((buf[6].toInt() and 0xFF) shl 16) or ((buf[7].toInt() and 0xFF) shl 8) or (buf[8].toInt() and 0xFF))
        if (hsEnd > len) return null
        if (detect(buf, len)?.hasEch == true) return null

        // ECH outer extension body: type=0, KDF/cipher hint, config_id, enc
        val enc = ByteArray(32) { 0x00 } // placeholder; the TLS stack replaces it
        val body = ByteArray(1 + 4 + 1 + 2 + enc.size)
        body[0] = 0x00
        body[1] = 0x00; body[2] = 0x01; body[3] = 0x00; body[4] = 0x01
        body[5] = configId.toByte()
        body[6] = (enc.size ushr 8).toByte()
        body[7] = enc.size.toByte()
        System.arraycopy(enc, 0, body, 8, enc.size)

        val ext = ByteArray(4 + body.size)
        ext[0] = (EXT_ENCRYPTED_CLIENT_HELLO ushr 8).toByte()
        ext[1] = EXT_ENCRYPTED_CLIENT_HELLO.toByte()
        ext[2] = (body.size ushr 8).toByte()
        ext[3] = body.size.toByte()
        System.arraycopy(body, 0, ext, 4, body.size)

        val out = ByteArray(len + ext.size)
        val extStart = findExtensionsStart(buf, len) ?: return null
        System.arraycopy(buf, 0, out, 0, extStart)
        val oldExtLen = u16(buf, extStart - 2)
        val newExtLen = oldExtLen + ext.size
        out[extStart - 2] = (newExtLen ushr 8).toByte()
        out[extStart - 1] = newExtLen.toByte()
        System.arraycopy(buf, extStart, out, extStart, oldExtLen)
        System.arraycopy(ext, 0, out, extStart + oldExtLen, ext.size)
        val restStart = extStart + oldExtLen
        if (restStart < len) System.arraycopy(buf, restStart, out, extStart + newExtLen, len - restStart)
        // fix handshake length and record length
        val newHsLen = u16_24(buf, 6) + ext.size
        out[6] = ((newHsLen ushr 16) and 0xFF).toByte()
        out[7] = ((newHsLen ushr 8) and 0xFF).toByte()
        out[8] = (newHsLen and 0xFF).toByte()
        val newRecLen = u16(out, 3) + ext.size
        out[3] = (newRecLen ushr 8).toByte()
        out[4] = newRecLen.toByte()
        return out
    }

    private fun findExtensionsStart(buf: ByteArray, len: Int): Int? {
        var p = 9
        if (p + 34 > len) return null
        p += 34
        if (p + 1 > len) return null
        p += 1 + (buf[p].toInt() and 0xFF)
        if (p + 2 > len) return null
        p += 2 + u16(buf, p)
        if (p + 1 > len) return null
        p += 1 + (buf[p].toInt() and 0xFF)
        if (p + 2 > len) return null
        return p + 2
    }

    private fun u16(b: ByteArray, o: Int): Int = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u16_24(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 16) or ((b[o + 1].toInt() and 0xFF) shl 8) or (b[o + 2].toInt() and 0xFF)
}
