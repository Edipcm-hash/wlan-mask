package io.wlanmask.app.info

import io.wlanmask.app.Logs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Public IP / ISP lookup used by the home screen. No identifiers are sent. */
object NetworkInfo {

    data class Result(
        val ip: String = "",
        val isp: String = "",
        val city: String = "",
        val country: String = "",
        val asn: String = "",
        val ok: Boolean = false,
        val error: String? = null,
    ) {
        fun oneLine(): String = when {
            !ok -> error ?: "no data"
            else -> listOf(isp, ip).filter { it.isNotBlank() }.joinToString(" · ")
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .build()

    private val endpoints = listOf(
        "https://ipapi.co/json/",
        "https://ipinfo.io/json",
        "http://ip-api.com/json/?fields=status,country,city,isp,as,query",
    )

    suspend fun fetch(): Result = withContext(Dispatchers.IO) {
        for (url in endpoints) {
            try {
                val req = Request.Builder().url(url).header("User-Agent", "W-LanMask/1.0").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: return@use
                    parse(url, body)?.let { return@withContext it }
                }
            } catch (t: Throwable) {
                Logs.d("Net", "ip lookup $url: ${t.message}")
            }
        }
        Result(ok = false, error = "offline")
    }

    fun parse(url: String, body: String): Result? = try {
        val o = JSONObject(body)
        when {
            url.contains("ipapi.co") -> Result(
                ip = o.optString("ip"),
                isp = o.optString("org").ifBlank { o.optString("asn") },
                city = o.optString("city"),
                country = o.optString("country_name"),
                asn = o.optString("asn"),
                ok = true,
            )
            url.contains("ipinfo.io") -> Result(
                ip = o.optString("ip"),
                isp = o.optString("org"),
                city = o.optString("city"),
                country = o.optString("country"),
                asn = o.optString("org").substringBefore(' '),
                ok = true,
            )
            else -> if (o.optString("status") == "success" || o.has("query")) {
                Result(
                    ip = o.optString("query"),
                    isp = o.optString("isp"),
                    city = o.optString("city"),
                    country = o.optString("country"),
                    asn = o.optString("as"),
                    ok = true,
                )
            } else null
        }
    } catch (_: Throwable) {
        null
    }
}
