package io.wlanmask.app.info

import java.util.Locale

/** Human formatting used across the UI. Pure functions, easy to test. */
object Fmt {

    fun bytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024.0
        var i = 0
        while (value >= 1024 && i < units.size - 1) {
            value /= 1024.0
            i++
        }
        return if (value >= 100) "${value.toInt()} ${units[i]}"
        else String.format(Locale.US, "%.1f %s", value, units[i])
    }

    /** Bytes per second as a compact speed label. */
    fun speed(bytesPerSecond: Long): String =
        if (bytesPerSecond <= 0) "0 B/s" else bytes(bytesPerSecond) + "/s"

    fun uptime(ms: Long): String {
        val sec = (ms / 1000).coerceAtLeast(0)
        val d = sec / 86400
        val h = (sec % 86400) / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        return when {
            d > 0 -> String.format(Locale.US, "%dd %02d:%02d", d, h, m)
            h > 0 -> String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            else -> String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun count(value: Long): String = when {
        value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
        value >= 10_000 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
        else -> value.toString()
    }

    /** Masks a public IP for screenshots, e.g. 203.0.113.42 -> 203.0.***.42 */
    fun maskIp(ip: String): String {
        if (ip.isBlank()) return "—"
        return if (ip.contains(':')) {
            ip.split(':').take(2).joinToString(":") + ":***"
        } else {
            val parts = ip.split('.')
            if (parts.size == 4) "${parts[0]}.${parts[1]}.***.${parts[3]}" else "***"
        }
    }
}
