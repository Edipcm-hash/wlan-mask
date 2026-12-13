package io.wlanmask.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.wlanmask.app.config.DnsProvider
import io.wlanmask.app.config.ProfileType
import io.wlanmask.app.config.SplitMode
import io.wlanmask.app.config.TunnelSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wlanmask_settings")

/**
 * Persists [TunnelSettings] as a compact string so no migration code is needed
 * for added fields; missing keys fall back to defaults.
 */
class SettingsRepository(private val context: Context) {

    private val key = stringPreferencesKey("tunnel_settings_v2")
    private val _settings = MutableStateFlow(TunnelSettings())
    val settings: StateFlow<TunnelSettings> = _settings.asStateFlow()

    @Volatile
    private var loaded = false

    suspend fun ensureLoaded(): TunnelSettings {
        if (!loaded) {
            val stored = runCatching { context.dataStore.data.first()[key] }.getOrNull()
            if (stored != null) {
                SettingsCodec.decode(stored)?.let { _settings.value = it }
            }
            loaded = true
        }
        return _settings.value
    }

    suspend fun save(settings: TunnelSettings) {
        val normalized = settings.normalized()
        _settings.value = normalized
        loaded = true
        context.dataStore.edit { it[key] = SettingsCodec.encode(normalized) }
    }

    fun current(): TunnelSettings = _settings.value
    fun isLoaded(): Boolean = loaded
}

/** Percent-encoded key/value serialisation; tolerant to older payloads. */
object SettingsCodec {
    fun encode(s: TunnelSettings): String {
        val parts = linkedMapOf(
            "pt" to s.profileType.name,
            "h" to s.host,
            "p" to s.port.toString(),
            "u" to s.username,
            "pw" to s.password,
            "dpi" to s.dpiEvasionEnabled.toString(),
            "sm" to s.splitMode.name,
            "fs" to s.fragmentSize.toString(),
            "fd" to s.fragmentDelayMs.toString(),
            "so" to s.sniObfuscate.toString(),
            "dp" to s.dnsProvider.name,
            "cu" to s.customDohUrl,
            "df" to s.dnsFallback.toString(),
            "bu" to s.blockUdp.toString(),
            "lan" to s.allowLan.toString(),
            "ks" to s.killSwitch.toString(),
            "as" to s.autoStart.toString(),
            "v6" to s.ipv6Enabled.toString(),
            "pin" to s.pinnedApps.joinToString(","),
            "ab" to s.adBlockEnabled.toString(),
            "abp" to s.paranoidBlocking.toString(),
            "abw" to s.adBlockWhitelist.joinToString(","),
            "tb" to s.torrentBoost.toString(),
            "lsb" to s.largeSocketBuffers.toString(),
            "quic" to s.quicEnabled.toString(),
            "dns_only" to s.dnsOnlyMode.toString(),
            "split_tls" to s.splitTlsRecords.toString(),
            "mask" to s.trafficMasking.toString(),
            "mask_lvl" to s.maskingLevel.toString(),
            "pin_en" to s.pinEnabled.toString(),
            "pin_s" to s.pinSalt,
            "pin_h" to s.pinHash,
            "bio" to s.biometricUnlock.toString(),
            "ip" to s.showPublicIp.toString(),
            "log" to s.liveLog.toString(),
        )
        return parts.entries.joinToString("&") { (k, v) -> "$k=${enc(v)}" }
    }

    fun decode(raw: String): TunnelSettings? {
        if (raw.isBlank()) return null
        return try {
            val map = raw.split('&').mapNotNull {
                val i = it.indexOf('=')
                if (i <= 0) null else it.substring(0, i) to dec(it.substring(i + 1))
            }.toMap()
            TunnelSettings(
                profileType = runCatching { ProfileType.valueOf(map["pt"] ?: "DIRECT") }.getOrDefault(ProfileType.DIRECT),
                host = map["h"] ?: "",
                port = map["p"]?.toIntOrNull() ?: 1080,
                username = map["u"] ?: "",
                password = map["pw"] ?: "",
                dpiEvasionEnabled = map["dpi"]?.toBooleanStrictOrNull() ?: true,
                splitMode = runCatching { SplitMode.valueOf(map["sm"] ?: "SNI") }.getOrDefault(SplitMode.SNI),
                fragmentSize = map["fs"]?.toIntOrNull() ?: 2,
                fragmentDelayMs = map["fd"]?.toIntOrNull() ?: 0,
                sniObfuscate = map["so"]?.toBooleanStrictOrNull() ?: true,
                dnsProvider = runCatching { DnsProvider.valueOf(map["dp"] ?: "CLOUDFLARE") }.getOrDefault(DnsProvider.CLOUDFLARE),
                customDohUrl = map["cu"] ?: "",
                dnsFallback = map["df"]?.toBooleanStrictOrNull() ?: true,
                blockUdp = map["bu"]?.toBooleanStrictOrNull() ?: true,
                allowLan = map["lan"]?.toBooleanStrictOrNull() ?: true,
                killSwitch = map["ks"]?.toBooleanStrictOrNull() ?: true,
                autoStart = map["as"]?.toBooleanStrictOrNull() ?: false,
                ipv6Enabled = map["v6"]?.toBooleanStrictOrNull() ?: true,
                pinnedApps = splitSet(map["pin"]),
                adBlockEnabled = map["ab"]?.toBooleanStrictOrNull() ?: true,
                paranoidBlocking = map["abp"]?.toBooleanStrictOrNull() ?: false,
                adBlockWhitelist = splitSet(map["abw"]),
                torrentBoost = map["tb"]?.toBooleanStrictOrNull() ?: true,
                largeSocketBuffers = map["lsb"]?.toBooleanStrictOrNull() ?: true,
                quicEnabled = map["quic"]?.toBooleanStrictOrNull() ?: true,
                dnsOnlyMode = map["dns_only"]?.toBooleanStrictOrNull() ?: false,
                splitTlsRecords = map["split_tls"]?.toBooleanStrictOrNull() ?: true,
                trafficMasking = map["mask"]?.toBooleanStrictOrNull() ?: true,
                maskingLevel = map["mask_lvl"]?.toIntOrNull() ?: 1,
                pinEnabled = map["pin_en"]?.toBooleanStrictOrNull() ?: false,
                pinSalt = map["pin_s"] ?: "",
                pinHash = map["pin_h"] ?: "",
                biometricUnlock = map["bio"]?.toBooleanStrictOrNull() ?: false,
                showPublicIp = map["ip"]?.toBooleanStrictOrNull() ?: true,
                liveLog = map["log"]?.toBooleanStrictOrNull() ?: true,
            ).normalized()
        } catch (_: Throwable) {
            null
        }
    }

    private fun splitSet(raw: String?): Set<String> =
        (raw ?: "").split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()

    private fun enc(v: String): String = java.net.URLEncoder.encode(v, "UTF-8")
    private fun dec(v: String): String = java.net.URLDecoder.decode(v, "UTF-8")
}
