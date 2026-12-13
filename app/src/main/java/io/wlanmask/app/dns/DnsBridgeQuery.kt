package io.wlanmask.app.dns

/** Builds minimal DNS queries for the tunnel's internal lookups. */
object DnsBridgeQuery {
    /** Returns a wire-format A (type 1) query for [host]. */
    fun aRecord(host: String, id: Int = java.security.SecureRandom().nextInt(0xFFFF)): ByteArray {
        val out = java.io.ByteArrayOutputStream(64)
        out.write(byteArrayOf((id ushr 8).toByte(), id.toByte()))
        out.write(byteArrayOf(0x01, 0x00)) // RD
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        for (label in host.split('.')) {
            if (label.isEmpty()) continue
            val b = label.toByteArray(Charsets.US_ASCII)
            out.write(b.size)
            out.write(b)
        }
        out.write(0)
        out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01)) // A, IN
        return out.toByteArray()
    }

    /** Returns a wire-format AAAA (type 28) query for [host]. */
    fun aaaaRecord(host: String, id: Int = java.security.SecureRandom().nextInt(0xFFFF)): ByteArray {
        val q = aRecord(host, id)
        q[q.size - 4] = 0x00
        q[q.size - 3] = 0x1C
        return q
    }
}
