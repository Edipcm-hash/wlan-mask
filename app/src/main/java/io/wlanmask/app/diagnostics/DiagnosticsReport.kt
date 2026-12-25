package io.wlanmask.app.diagnostics

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import io.wlanmask.app.MaskApp
import io.wlanmask.app.info.DeviceInfo
import io.wlanmask.app.state.ConnectionState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Collects a self-contained failure report: device, Android build, VPN/network state,
 * kernel switches that are known to break userspace tunnels, the last log lines and the
 * current counters. The report is a plain text file the user can share in one tap.
 */
object DiagnosticsReport {

    fun build(context: Context): String {
        val app = context.applicationContext as MaskApp
        val sb = StringBuilder(8192)
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())

        sb.appendLine("W-Lan//Mask diagnostic report")
        sb.appendLine("generated: $stamp")
        sb.appendLine()

        val device = DeviceInfo.read()
        sb.appendLine("[device]")
        sb.appendLine("model=${device.display}")
        sb.appendLine("brand=${device.brand} manufacturer=${device.manufacturer}")
        sb.appendLine("android=${device.android} sdk=${device.sdk} abi=${device.abi}")
        sb.appendLine("fingerprint=${Build.FINGERPRINT}")
        sb.appendLine("kernel=${System.getProperty("os.version")}")
        sb.appendLine()

        sb.appendLine("[app]")
        sb.appendLine("version=${io.wlanmask.app.BuildConfig.VERSION_NAME} (${io.wlanmask.app.BuildConfig.VERSION_CODE})")
        sb.appendLine("package=${context.packageName}")
        sb.appendLine("vpnPermission=${VpnService.prepare(context) == null}")
        sb.appendLine()

        val state = app.tunnelState.state.value
        sb.appendLine("[tunnel]")
        sb.appendLine("connection=${state.connection}")
        sb.appendLine("summary=${state.profileSummary}")
        sb.appendLine("error=${state.error ?: "-"}")
        val s = state.stats
        sb.appendLine("bytesUp=${s.bytesUp} bytesDown=${s.bytesDown}")
        sb.appendLine("connections=${s.connections} failed=${s.connectionsFailed} active=${s.activeConnections}")
        sb.appendLine("dns=${s.dnsQueries} adsBlocked=${s.adsBlocked} udpBlocked=${s.udpBlocked} udpFlows=${s.udpFlows}")
        sb.appendLine("uptimeMs=${s.uptimeMs}")
        sb.appendLine()

        sb.appendLine("[network]")
        runCatching {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            cm.allNetworks.forEach { n ->
                val caps = cm.getNetworkCapabilities(n)
                val lp = cm.getLinkProperties(n)
                sb.appendLine("network=${n} vpn=${caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)} " +
                    "wifi=${caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)} " +
                    "cell=${caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)} " +
                    "validated=${caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)}")
                if (lp != null) {
                    sb.appendLine("  iface=${lp.interfaceName} addrs=${lp.linkAddresses}")
                    sb.appendLine("  dns=${lp.dnsServers} routes=${lp.routes}")
                }
            }
        }.onFailure { sb.appendLine("network dump failed: $it") }
        sb.appendLine()

        sb.appendLine("[kernel switches]")
        for (path in KERNEL_PATHS) {
            val value = runCatching { File(path).readText().trim() }.getOrNull() ?: "unreadable"
            sb.appendLine("$path=$value")
        }
        sb.appendLine()

        sb.appendLine("[settings]")
        val cfg = app.settings.current()
        sb.appendLine("profile=${cfg.profileType} host=${cfg.host} port=${cfg.port}")
        sb.appendLine("split=${cfg.splitMode} delay=${cfg.fragmentDelayMs} splitTlsRecords=${cfg.splitTlsRecords}")
        sb.appendLine("masking=${cfg.trafficMasking} level=${cfg.maskingLevel} quic=${cfg.quicEnabled}")
        sb.appendLine("dns=${cfg.dnsProvider} fallback=${cfg.dnsFallback} blockUdp=${cfg.blockUdp}")
        sb.appendLine("adBlock=${cfg.adBlockEnabled} paranoid=${cfg.paranoidBlocking} torrent=${cfg.torrentBoost}")
        sb.appendLine("ipv6=${cfg.ipv6Enabled} lan=${cfg.allowLan} killSwitch=${cfg.killSwitch}")
        sb.appendLine()

        sb.appendLine("[dns log]")
        app.dnsLog.snapshot().takeLast(40).forEach {
            sb.appendLine("${it.host} ${it.outcome} ${it.elapsedMs}ms")
        }
        sb.appendLine()

        sb.appendLine("[packet trace]")
        sb.appendLine("SYN/FIN/RST and DNS complete; other TCP/UDP packets sampled 1:16")
        sb.appendLine(io.wlanmask.app.diagnostics.PacketTrace.format(120))
        sb.appendLine()
        sb.appendLine("[tunnel self test]")
        runCatching {
            val results = io.wlanmask.app.diagnostics.TunnelSelfTest.run(context)
            results.forEach { r -> sb.appendLine("${r.name}: ok=${r.ok} ${r.ms}ms ${r.detail}") }
            if (results.isEmpty()) sb.appendLine("no VPN network found")
        }.onFailure { sb.appendLine("self test failed: $it") }
        sb.appendLine()
        sb.appendLine("[log]")
        io.wlanmask.app.Logs.dump().takeLast(300).forEach { sb.appendLine(it.formatted()) }

        return sb.toString()
    }

    /**
     * Writes the report into the app's cache and returns the file, so the UI can hand it
     * to a share sheet or the GitHub issue template.
     */
    fun write(context: Context): File = writeText(context, build(context))

    /** Writes an already generated report without re-running the network self test. */
    fun writeText(context: Context, text: String): File {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "wlan-mask-report-${System.currentTimeMillis()}.txt")
        file.writeText(text)
        return file
    }

    /** A compact one-line summary for logs and the UI banner. */
    fun shortSummary(context: Context): String {
        val app = context.applicationContext as MaskApp
        val state = app.tunnelState.state.value
        return "state=${state.connection} up=${state.stats.bytesUp} down=${state.stats.bytesDown} " +
            "conns=${state.stats.connections}/${state.stats.connectionsFailed} " +
            "dns=${state.stats.dnsQueries}"
    }

    /** Android's VPN state is only observable indirectly; this is our best signal. */
    fun isVpnUp(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }.getOrDefault(false)

    private val KERNEL_PATHS = listOf(
        "/proc/sys/net/ipv4/conf/all/accept_local",
        "/proc/sys/net/ipv4/conf/tun0/accept_local",
        "/proc/sys/net/ipv4/conf/all/rp_filter",
        "/proc/sys/net/ipv4/conf/tun0/rp_filter",
    )
}
