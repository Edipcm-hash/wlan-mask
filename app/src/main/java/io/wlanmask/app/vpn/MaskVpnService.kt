package io.wlanmask.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import io.wlanmask.app.MaskApp
import io.wlanmask.app.Logs
import io.wlanmask.app.R
import io.wlanmask.app.config.TunnelSettings
import io.wlanmask.app.core.TunnelCore
import io.wlanmask.app.core.TunnelStats
import io.wlanmask.app.data.SettingsCodec
import io.wlanmask.app.dns.DnsPath
import io.wlanmask.app.dns.DnsResult
import io.wlanmask.app.state.DnsOutcome
import io.wlanmask.app.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Owns the Android VPN interface and the userspace network stack.
 * Everything runs in-process; there is no external daemon and no root.
 */
class MaskVpnService : VpnService() {

    private var iface: ParcelFileDescriptor? = null
    private var core: TunnelCore? = null
    private var stats: TunnelStats? = null
    private var settings: TunnelSettings = TunnelSettings()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var notifyJob: Job? = null
    private var lastNotifyText: String? = null

    private val app get() = MaskApp.get()

    override fun onCreate() {
        super.onCreate()
        createChannel()
        instance = this
        Logs.i("Vpn", "service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            return START_NOT_STICKY
        }
        intent?.getStringExtra(EXTRA_SETTINGS)?.let { raw ->
            SettingsCodec.decode(raw)?.let { settings = it }
        }

        startForegroundSafely(getString(R.string.status_connecting))
        if (core == null) startTunnel() else notifyState()
        return START_NOT_STICKY
    }

    private fun startTunnel() {
        lastNotifyText = null
        val validation = settings.validate()
        if (validation != null) {
            fail(validation)
            return
        }
        app.tunnelState.setConnecting(settings.summary())
        try {
            val builder = Builder()
                .setSession("W-Lan//Mask")
                .setMtu(MTU)
                .addAddress(TUN_V4, 32)
                // DNS-only fallback keeps the device online even when the userspace TCP
                // stack cannot deliver replies on a specific OEM kernel.
                .addRoute(if (settings.dnsOnlyMode) TUN_DNS_V4 else "0.0.0.0", if (settings.dnsOnlyMode) 32 else 0)
                // Kernel delivery of synthesised replies depends on a host route for the
                // tun address on some OEM kernels (Pixel/Android 15). Add it explicitly.
                .addRoute(TUN_V4, 32)
                .addRoute(TUN_DNS_V4, 32)
                // DNS replies come from the bridge address inside the same /24 so the
                // kernel routes them into the tun instead of treating them as on-link.
                .addRoute("10.7.0.0", 24)
                .addDnsServer(TUN_DNS_V4)

            if (settings.ipv6Enabled) {
                builder.addAddress(TUN_V6, 128)
                if (ADVERTISE_V6_DNS) {
                    builder.addRoute("::", 0).addDnsServer(TUN_DNS_V6)
                }
            } else {
                builder.addAddress(TUN_V6, 128)
            }

            if (settings.allowLan) {
                builder.addRoute("10.0.0.0", 8)
                builder.addRoute("172.16.0.0", 12)
                builder.addRoute("192.168.0.0", 16)
            }

            // Our own app is intentionally NOT excluded from the VPN: the in-app self test
            // and the ISP panel must really traverse the tunnel. Internal sockets (DoT,
            // DoH, UDP, upstream TCP) are protected explicitly instead.
            // In pinned-app mode our package is added to the allowed list so diagnostics work.
            if (settings.pinnedApps.isNotEmpty()) {
                for (pkg in settings.pinnedApps) {
                    runCatching { builder.addAllowedApplication(pkg) }
                }
                runCatching { builder.addAllowedApplication(packageName) }
            }

            if ((settings.killSwitch || settings.paranoidBlocking) && !settings.dnsOnlyMode) builder.setBlocking(true)

            val pfd = builder.establish() ?: run {
                fail(getString(R.string.err_vpn_denied))
                return
            }
            iface = pfd
            val s = TunnelStats()
            stats = s
            app.tunnelState.attachStats(s)

            val tunnelCore = TunnelCore(
                settings = settings,
                tun = pfd,
                protectSocket = { socket -> protect(socket) },
                protectDatagram = { socket -> protect(socket) },
                stats = s,
                onDns = ::onDnsResult,
                bootstrapDns = ::bootstrapLookup,
                onFatal = {
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        if (core != null) {
                            Logs.w("Vpn", "tunnel reader died; stopping the VPN")
                            stopTunnel()
                        }
                    }
                },
            )
            core = tunnelCore
            tunnelCore.start()

            app.tunnelState.setConnected(settings.summary())
            notifyState()
            scheduleNotifications()
            Logs.i("Vpn", "tunnel established: ${settings.summary()}")
        } catch (t: Throwable) {
            Logs.e("Vpn", "establish failed", t)
            fail(t.message ?: getString(R.string.err_generic))
        }
    }

    /**
     * Bootstrap DNS over the underlying network. Only used when a DoH provider hostname
     * is not in the fixed list and the resolver must not ask the tunnel it is powering.
     */
    private fun bootstrapLookup(host: String): Array<java.net.InetAddress>? = runCatching {
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        val network = cm.allNetworks.firstOrNull { n ->
            val caps = cm.getNetworkCapabilities(n)
            caps != null &&
                !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } ?: cm.allNetworks.firstOrNull { n ->
            val caps = cm.getNetworkCapabilities(n)
            caps != null &&
                !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } ?: return@runCatching null
        network.getAllByName(host)
    }.getOrNull()

    private fun onDnsResult(result: DnsResult) {
        when (result.path) {
            DnsPath.FAILED -> stats?.dnsFailed?.incrementAndGet()
            DnsPath.CACHE -> stats?.dnsCacheHits?.incrementAndGet()
            DnsPath.BLOCKED -> stats?.adsBlocked?.incrementAndGet()
            else -> Unit
        }
        stats?.dnsQueries?.incrementAndGet()
        val outcome = when (result.path) {
            DnsPath.DOT -> DnsOutcome.DOT
            DnsPath.DOH -> DnsOutcome.DOH
            DnsPath.CACHE -> DnsOutcome.CACHE
            DnsPath.FALLBACK, DnsPath.EXCEPTION -> DnsOutcome.FALLBACK
            DnsPath.BLOCKED -> DnsOutcome.BLOCKED
            DnsPath.FAILED -> DnsOutcome.FAILED
        }
        app.dnsLog.add(result.host, outcome, result.elapsedMs)
    }

    private fun scheduleNotifications() {
        notifyJob?.cancel()
        notifyJob = scope.launch {
            while (isActive) {
                delay(3000)
                val running = core != null
                if (!running) break
                app.tunnelState.refreshStats()
                notifyState()
            }
        }
    }

    private fun notifyState() {
        val s = stats?.snapshot() ?: return
        val text = getString(
            R.string.vpn_notification_text_stats,
            formatBytes(s.bytesUp),
            formatBytes(s.bytesDown),
        )
        // The counters change every 3 s only when traffic is flowing. Redrawing the
        // notification with identical text woke the system notification shade for nothing.
        if (text == lastNotifyText) return
        lastNotifyText = text
        val nm = getSystemService(NotificationManager::class.java)
        runCatching {
            nm.notify(NOTIFICATION_ID, buildNotification(text))
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, MaskVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.vpn_notification_title))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .addAction(0, getString(R.string.vpn_notification_stop), stop)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.vpn_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.vpn_notification_channel_desc)
                    setShowBadge(false)
                    enableVibration(false)
                    enableLights(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun startForegroundSafely(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID, notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    fun stopTunnel() {
        Logs.i("Vpn", "stop requested")
        runCatching { core?.stop() }
        core = null
        runCatching { iface?.close() }
        iface = null
        app.tunnelState.detachStats()
        app.tunnelState.setDisconnected()
        notifyJob?.cancel()
        notifyJob = null
        stats = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    private fun fail(reason: String) {
        Logs.w("Vpn", "failed: $reason")
        runCatching { iface?.close() }
        iface = null
        core = null
        app.tunnelState.detachStats()
        app.tunnelState.setError(reason)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        runCatching { stopSelf() }
    }

    override fun onRevoke() {
        Logs.w("Vpn", "revoked by the system or another VPN")
        stopTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        instance = null
        runCatching { core?.stop() }
        core = null
        runCatching { iface?.close() }
        iface = null
        app.tunnelState.detachStats()
        if (app.tunnelState.isRunning()) app.tunnelState.setDisconnected()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "io.wlanmask.app.action.START"
        const val ACTION_STOP = "io.wlanmask.app.action.STOP"
        const val ACTION_SET_SETTINGS = "io.wlanmask.app.action.SET_SETTINGS"
        const val EXTRA_SETTINGS = "settings"

        private const val CHANNEL_ID = "wlanmask_status"
        private const val NOTIFICATION_ID = 0x4147

        private const val MTU = 1400
        /**
         * The tun address doubles as the source address the kernel picks for routed
         * flows. If it were also the address we send replies *to*, Linux treats those
         * packets as local-to-local and drops them unless `accept_local=1`. Advertising
         * an unused address here keeps the client source (10.7.0.5) distinct from the
         * DNS bridge (10.7.0.2) that replies are addressed to.
         */
        private const val TUN_V4 = "10.7.0.5"
        private const val TUN_DNS_V4 = "10.7.0.2"
        private const val TUN_V6 = "fd00:a6e1::1"
        private const val TUN_DNS_V6 = "fd00:a6e1::2"

        /**
         * When IPv6 support is enabled we intentionally do not add a ::/0 route or an
         * IPv6 DNS server: the userspace stack terminates every flow and maps IPv6
         * destinations onto the hostname's IPv4 address. Keeping IPv6 out of Android's
         * resolver path avoids the classic dual-stack blackhole (IPv6 SYN with no
         * working egress) without slowing anything down.
         */
        private const val ADVERTISE_V6_DNS = false

        @Volatile
        var instance: MaskVpnService? = null
            private set

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val units = arrayOf("KB", "MB", "GB", "TB")
            var v = bytes.toDouble() / 1024.0
            var i = 0
            while (v >= 1024 && i < units.size - 1) {
                v /= 1024.0
                i++
            }
            return if (v >= 100) "${v.toInt()} ${units[i]}" else String.format(java.util.Locale.US, "%.1f %s", v, units[i])
        }
    }
}
