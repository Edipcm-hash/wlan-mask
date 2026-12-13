package io.wlanmask.app.info

import android.os.Build

/** Device identity shown on the home screen. Formatted without third-party libs. */
object DeviceInfo {

    data class Info(
        val brand: String,
        val model: String,
        val manufacturer: String,
        val android: String,
        val sdk: Int,
        val abi: String,
        val display: String,
    )

    fun read(): Info {
        val brand = titleCase(Build.BRAND ?: "unknown")
        val model = (Build.MODEL ?: "unknown").trim()
        val manufacturer = titleCase(Build.MANUFACTURER ?: "unknown")
        return Info(
            brand = brand,
            model = model,
            manufacturer = manufacturer,
            android = Build.VERSION.RELEASE ?: "?",
            sdk = Build.VERSION.SDK_INT,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "?",
            display = displayName(brand, model),
        )
    }

    /** "Nothing Phone (2)" instead of "nothing A065". */
    fun displayName(brand: String, model: String): String {
        val b = brand.trim()
        val m = model.trim()
        if (m.isEmpty()) return b
        if (m.startsWith(b, ignoreCase = true)) return m
        return "$b $m"
    }

    fun titleCase(raw: String): String = raw.split(' ', '-', '_')
        .filter { it.isNotEmpty() }
        .joinToString(" ") { part -> part.replaceFirstChar { c -> c.uppercaseChar() } }
}
