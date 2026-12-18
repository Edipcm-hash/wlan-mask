package io.wlanmask.app.state

import io.wlanmask.app.core.TunnelStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

enum class ConnectionState { IDLE, CONNECTING, CONNECTED, DISCONNECTED, ERROR }

data class TunnelUiState(
    val connection: ConnectionState = ConnectionState.IDLE,
    val error: String? = null,
    val stats: TunnelStats.Snapshot = TunnelStats.Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    val profileSummary: String = "",
) {
    val isBusy: Boolean get() = connection == ConnectionState.CONNECTING
    val isRunning: Boolean get() = connection == ConnectionState.CONNECTED
}

/** Process-wide tunnel state observed by the UI, the tile and the notification. */
class TunnelState {
    private val _state = MutableStateFlow(TunnelUiState())
    val state: StateFlow<TunnelUiState> = _state.asStateFlow()

    @Volatile
    var stats: TunnelStats? = null
        private set

    fun attachStats(s: TunnelStats) {
        stats = s
        refreshStats()
    }

    fun detachStats() {
        stats = null
    }

    fun refreshStats() {
        val s = stats ?: return
        _state.value = _state.value.copy(stats = s.snapshot())
    }

    fun setConnecting(summary: String) {
        _state.value = _state.value.copy(connection = ConnectionState.CONNECTING, error = null, profileSummary = summary)
    }

    fun setConnected(summary: String) {
        _state.value = _state.value.copy(connection = ConnectionState.CONNECTED, error = null, profileSummary = summary)
        refreshStats()
    }

    fun setDisconnected(summary: String = _state.value.profileSummary) {
        _state.value = _state.value.copy(connection = ConnectionState.DISCONNECTED, error = null, profileSummary = summary)
    }

    fun setIdle() {
        _state.value = _state.value.copy(connection = ConnectionState.IDLE, error = null)
    }

    fun setError(message: String) {
        _state.value = _state.value.copy(connection = ConnectionState.ERROR, error = message)
    }

    fun isRunning(): Boolean = _state.value.connection == ConnectionState.CONNECTED
}

enum class DnsOutcome { DOT, DOH, CACHE, FALLBACK, FAILED, BLOCKED }

data class DnsQueryEntry(
    val seq: Long,
    val host: String,
    val outcome: DnsOutcome,
    val elapsedMs: Long,
    val time: Long,
)

/** Bounded, thread-safe log of recent DNS lookups for the in-app diagnostics list. */
class DnsQueryLog(private val capacity: Int = 120) {
    private val items = ArrayDeque<DnsQueryEntry>(capacity)
    private val counter = AtomicLong(0)

    @Volatile
    var version: Long = 0
        private set

    fun add(host: String?, outcome: DnsOutcome, elapsedMs: Long) {
        val h = host?.takeIf { it.isNotBlank() } ?: "(unknown)"
        synchronized(items) {
            if (items.size >= capacity) items.removeFirst()
            items.addLast(DnsQueryEntry(counter.incrementAndGet(), h, outcome, elapsedMs, System.currentTimeMillis()))
            version++
        }
    }

    fun snapshot(): List<DnsQueryEntry> = synchronized(items) { items.toList() }

    fun clear() {
        synchronized(items) {
            items.clear()
            version++
        }
    }
}

