package io.wlanmask.app.ui

import android.app.Application
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.wlanmask.app.Logs
import io.wlanmask.app.MaskApp
import io.wlanmask.app.config.TunnelSettings
import io.wlanmask.app.data.SettingsCodec
import io.wlanmask.app.info.DeviceInfo
import io.wlanmask.app.info.NetworkInfo
import io.wlanmask.app.security.PinLock
import io.wlanmask.app.state.ConnectionState
import io.wlanmask.app.state.DnsQueryEntry
import io.wlanmask.app.state.TunnelUiState
import io.wlanmask.app.vpn.MaskVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NetSnapshot(
    val ip: String = "",
    val isp: String = "",
    val city: String = "",
    val country: String = "",
    val asn: String = "",
    val ok: Boolean = false,
    val loading: Boolean = false,
)

/** Rolling speed samples for the home-screen traffic graph (one sample per poll). */
data class SpeedHistory(
    val down: List<Long> = emptyList(),
    val up: List<Long> = emptyList(),
)

data class UiState(
    val settings: TunnelSettings = TunnelSettings(),
    val tunnel: TunnelUiState = TunnelUiState(),
    val dnsLog: List<DnsQueryEntry> = emptyList(),
    val logs: List<Logs.Line> = emptyList(),
    val logVersion: Long = 0,
    val device: DeviceInfo.Info = DeviceInfo.Info("", "", "", "", 0, "", ""),
    val network: NetSnapshot = NetSnapshot(),
    val loaded: Boolean = false,
    val speedUp: Long = 0,
    val speedDown: Long = 0,
    val speedHistory: SpeedHistory = SpeedHistory(),
    val unlocked: Boolean = false,
    val pinError: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val mask = app as MaskApp
    private val repo = mask.settings
    private val device = DeviceInfo.read()

    private val dnsVersion = MutableStateFlow(-1L)
    private val logs = MutableStateFlow<List<Logs.Line>>(emptyList())
    private val logVersion = MutableStateFlow(0L)
    private val network = MutableStateFlow(NetSnapshot())
    private val unlocked = MutableStateFlow(false)
    private val pinError = MutableStateFlow(false)
    private val speedUp = MutableStateFlow(0L)
    private val speedDown = MutableStateFlow(0L)
    private val speedHistory = MutableStateFlow(SpeedHistory())

    private var lastUp = 0L
    private var lastDown = 0L
    private var lastSpeedAt = 0L
    /** UI-state polling is paused while the activity is not visible: saves CPU and battery. */
    @Volatile
    private var uiVisible = false

    fun setUiVisible(visible: Boolean) {
        if (uiVisible == visible) return
        uiVisible = visible
        // Re-baseline the speed counters on return so a long pause cannot create a fake spike.
        if (visible) lastSpeedAt = 0L
    }

    init {
        viewModelScope.launch {
            repo.ensureLoaded()
            if (!repo.current().pinEnabled) unlocked.value = true
            var lastConnection = mask.tunnelState.state.value.connection
            while (isActive) {
                if (!uiVisible) {
                    delay(500)
                    continue
                }
                val v = mask.dnsLog.version
                if (v != dnsVersion.value) dnsVersion.value = v
                val lv = Logs.count()
                if (lv != logs.value.size.toLong()) {
                    logs.value = Logs.dump().takeLast(400)
                    logVersion.value = lv
                }
                val connection = mask.tunnelState.state.value.connection
                if (connection == ConnectionState.CONNECTED) {
                    mask.tunnelState.refreshStats()
                    computeSpeed()
                } else if (speedUp.value != 0L || speedDown.value != 0L || speedHistory.value.down.isNotEmpty()) {
                    speedUp.value = 0
                    speedDown.value = 0
                    speedHistory.value = SpeedHistory()
                    lastSpeedAt = 0L
                }
                if (connection != lastConnection) {
                    // Refresh the ISP panel once the default network actually changed.
                    // Our own app is inside the VPN, so the lookup then reports the egress
                    // ISP (the proxy's exit in SOCKS5/HTTP mode) rather than the local one.
                    lastConnection = connection
                    viewModelScope.launch {
                        delay(if (connection == ConnectionState.CONNECTED) 1500 else 600)
                        refreshNetwork()
                    }
                }
                delay(400)
            }
        }
    }

    private fun computeSpeed() {
        val snap = mask.tunnelState.state.value.stats
        val now = System.currentTimeMillis()
        if (lastSpeedAt == 0L) {
            lastSpeedAt = now
            lastUp = snap.bytesUp
            lastDown = snap.bytesDown
            return
        }
        val dt = (now - lastSpeedAt).coerceAtLeast(1)
        val du = (snap.bytesUp - lastUp).coerceAtLeast(0)
        val dd = (snap.bytesDown - lastDown).coerceAtLeast(0)
        speedUp.value = du * 1000 / dt
        speedDown.value = dd * 1000 / dt
        val previous = speedHistory.value
        speedHistory.value = SpeedHistory(
            down = (previous.down + speedDown.value).takeLast(GRAPH_SAMPLES),
            up = (previous.up + speedUp.value).takeLast(GRAPH_SAMPLES),
        )
        lastUp = snap.bytesUp
        lastDown = snap.bytesDown
        lastSpeedAt = now
    }

    private val unlockState = combine(unlocked, pinError) { u, e -> u to e }
    private val speedState = combine(speedUp, speedDown, speedHistory) { u, d, h -> Triple(u, d, h) }
    private val coreState = combine(
        repo.settings,
        mask.tunnelState.state,
        logs,
        network,
    ) { s, t, lines, net -> Quad(s, t, lines, net) }
    private val sideState = combine(dnsVersion, unlockState, speedState) { dnsVer, unlockPair, speedPair ->
        Triple(dnsVer, unlockPair, speedPair)
    }

    val state: StateFlow<UiState> = combine(coreState, sideState) { core, side ->
        val s = core.settings
        UiState(
            settings = s,
            tunnel = core.tunnel,
            dnsLog = mask.dnsLog.snapshot().asReversed(),
            logs = core.logs,
            logVersion = side.first,
            device = device,
            network = core.network,
            loaded = true,
            speedUp = side.third.first,
            speedDown = side.third.second,
            speedHistory = side.third.third,
            unlocked = side.second.first || !s.pinEnabled,
            pinError = side.second.second,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState(device = device))

    private data class Quad(
        val settings: TunnelSettings,
        val tunnel: TunnelUiState,
        val logs: List<Logs.Line>,
        val network: NetSnapshot,
    )

    fun save(settings: TunnelSettings) {
        viewModelScope.launch { repo.save(settings) }
    }

    fun current(): TunnelSettings = repo.current()

    fun vpnConsentIntent(): android.content.Intent? = VpnService.prepare(getApplication())

    fun connect(settings: TunnelSettings) {
        val n = settings.normalized()
        viewModelScope.launch { repo.save(n) }
        mask.tunnelState.setConnecting(n.summary())
        val intent = android.content.Intent(getApplication(), MaskVpnService::class.java)
            .setAction(MaskVpnService.ACTION_START)
            .putExtra(MaskVpnService.EXTRA_SETTINGS, SettingsCodec.encode(n))
        androidx.core.content.ContextCompat.startForegroundService(getApplication(), intent)
    }

    fun disconnect() {
        // 1) ask the service to tear the tunnel down
        val intent = android.content.Intent(getApplication(), MaskVpnService::class.java)
            .setAction(MaskVpnService.ACTION_STOP)
        runCatching { getApplication<Application>().startService(intent) }
        // 2) reflect it in the UI immediately
        mask.tunnelState.setDisconnected()
        speedUp.value = 0
        speedDown.value = 0
        speedHistory.value = SpeedHistory()
        lastSpeedAt = 0
        // 3) verify: if the VPN interface is still up after two seconds, force-stop the
        //    service so Android drops the tun and the key icon disappears.
        viewModelScope.launch {
            kotlinx.coroutines.delay(2000)
            val stillUp = runCatching {
                val cm = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
                cm.allNetworks.any {
                    cm.getNetworkCapabilities(it)
                        ?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true
                }
            }.getOrDefault(false)
            if (stillUp) {
                runCatching {
                    val stop = android.content.Intent(getApplication(), MaskVpnService::class.java)
                        .setAction(MaskVpnService.ACTION_STOP)
                    getApplication<Application>().startService(stop)
                }
            }
        }
    }

    fun refreshNetwork() {
        if (network.value.loading) return
        network.value = network.value.copy(loading = true)
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { NetworkInfo.fetch() }
            network.value = NetSnapshot(
                ip = res.ip,
                isp = res.isp,
                city = res.city,
                country = res.country,
                asn = res.asn,
                ok = res.ok,
                loading = false,
            )
        }
    }

    fun clearDnsLog() {
        mask.dnsLog.clear()
        dnsVersion.value = mask.dnsLog.version
    }

    fun clearLogs() {
        Logs.clear()
        logs.value = emptyList()
    }

    // ------------------------------------------------------------------ PIN lock

    fun unlock(pin: String) {
        val s = repo.current()
        if (!s.pinEnabled) {
            unlocked.value = true
            return
        }
        val ok = PinLock.verify(pin, PinLock.Stored(s.pinSalt, s.pinHash))
        if (ok) {
            unlocked.value = true
            pinError.value = false
        } else {
            pinError.value = true
        }
    }

    fun setPin(pin: String) {
        val stored = PinLock.create(pin)
        save(repo.current().copy(pinEnabled = true, pinSalt = stored.salt, pinHash = stored.hash))
        unlocked.value = true
    }

    fun disablePin() {
        save(repo.current().copy(pinEnabled = false, pinSalt = "", pinHash = ""))
        unlocked.value = true
    }

    fun lockNow() {
        unlocked.value = false
        pinError.value = false
    }

    fun clearPinError() {
        pinError.value = false
    }

    fun snapshotLogs(): List<Logs.Line> = Logs.dump()

    companion object {
        /** 50 samples at a 400 ms poll = the last ~20 seconds shown in the traffic graph. */
        const val GRAPH_SAMPLES = 50
    }
}
