package io.wlanmask.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.wlanmask.app.core.TunnelStats
import io.wlanmask.app.info.Fmt
import io.wlanmask.app.state.ConnectionState
import io.wlanmask.app.state.DnsOutcome
import io.wlanmask.app.ui.NetSnapshot
import io.wlanmask.app.ui.UiState
import io.wlanmask.app.ui.screenInsets
import io.wlanmask.app.ui.components.RingConnectButton
import io.wlanmask.app.ui.components.TrafficGraph
import io.wlanmask.app.ui.glyph.DotMatrixText
import io.wlanmask.app.ui.glyph.GlyphLogo
import io.wlanmask.app.ui.theme.MaskAccent
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskDanger
import io.wlanmask.app.ui.theme.MaskGreen
import io.wlanmask.app.ui.theme.MaskLine
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskSurface
import io.wlanmask.app.ui.theme.MaskText
import io.wlanmask.app.ui.theme.MaskWarn

@Composable
fun HomeScreen(
    state: UiState,
    onToggle: () -> Unit,
    onSecret: () -> Unit,
    onTerminal: () -> Unit,
    onSettings: () -> Unit,
    onGame: () -> Unit,
    onReport: () -> Unit = {},
    onRefreshNet: () -> Unit,
    onLock: () -> Unit,
    onRunTest: () -> Unit,
    testRunning: Boolean,
    testResults: List<io.wlanmask.app.diagnostics.CheckResult>,
) {
    val connected = state.tunnel.connection == ConnectionState.CONNECTED
    Column(
        Modifier
            .fillMaxSize()
            .background(MaskBg)
            .screenInsets()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        TopBar(connected, onTerminal, onSettings, onGame, onLock, onReport)

        Spacer(Modifier.height(28.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphLogo(size = 92.dp, color = MaskText, accent = MaskAccent)
                Spacer(Modifier.height(14.dp))
                DotMatrixText("W-LAN//MASK", cell = 2.1.dp, gap = 1.6.dp, color = MaskText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "WIRELESS / MASKED / YOURS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaskMuted,
                )
            }
        }

        Spacer(Modifier.height(30.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            RingConnectButton(
                connection = state.tunnel.connection,
                onToggle = onToggle,
                onSecret = onSecret,
            )
        }

        Spacer(Modifier.height(24.dp))
        TrafficPanel(state)

        if (connected && state.tunnel.stats.uptimeMs > 20_000 &&
            state.tunnel.stats.bytesDown == 0L && state.tunnel.stats.bytesUp < 4096
        ) {
            Spacer(Modifier.height(10.dp))
            NoTrafficBanner(onReport)
        }

        Spacer(Modifier.height(18.dp))
        val net = state.network
        NetworkPanel(net, state.settings.showPublicIp, onRefreshNet)

        Spacer(Modifier.height(12.dp))
        ShieldPanel(state, onRunTest, testRunning, testResults)

        Spacer(Modifier.height(12.dp))
        TerminalPreview(state, onTerminal)

        Spacer(Modifier.height(28.dp))
        Text(
            "W-LAN//MASK ${io.wlanmask.app.BuildConfig.VERSION_NAME} · FREE · OPEN SOURCE · GPL-3.0",
            style = MaterialTheme.typography.labelSmall,
            color = MaskMuted,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun TopBar(
    connected: Boolean,
    onTerminal: () -> Unit,
    onSettings: () -> Unit,
    onGame: () -> Unit,
    onLock: () -> Unit,
    onReport: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (connected) MaskGreen else MaskMuted),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            if (connected) "PROTECTED" else "STANDBY",
            style = MaterialTheme.typography.labelSmall,
            color = if (connected) MaskGreen else MaskMuted,
        )
        Spacer(Modifier.weight(1f))
        GlyphButton(">_", onTerminal)
        GlyphButton("PLAY", onGame)
        GlyphButton("PIN", onLock)
        GlyphButton("LOG", onReport)
        GlyphButton("SET", onSettings)
    }
}

@Composable
private fun NoTrafficBanner(onReport: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaskAccent.copy(alpha = 0.10f))
            .border(1.dp, MaskAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("CONNECTED, NO TRAFFIC", style = MaterialTheme.typography.labelSmall, color = MaskAccent)
            Text(
                "Something is blocking the tunnel. Tap LOG and send the report.",
                style = MaterialTheme.typography.bodySmall,
                color = MaskMuted,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "REPORT >",
            style = MaterialTheme.typography.labelSmall,
            color = MaskAccent,
            modifier = Modifier.clickable(onClick = onReport),
        )
    }
}

@Composable
private fun GlyphButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, MaskLine, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaskText)
    }
}

@Composable
private fun TrafficPanel(state: UiState) {
    val live = state.tunnel.connection == ConnectionState.CONNECTED
    val history = state.speedHistory
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("TRAFFIC", style = MaterialTheme.typography.labelSmall, color = MaskMuted)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (live) MaskGreen else MaskMuted),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (live) "LIVE · LAST 20 S" else "IDLE",
                style = MaterialTheme.typography.labelSmall,
                color = if (live) MaskGreen else MaskMuted,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TrafficStat("DOWN", Fmt.speed(state.speedDown), MaskGreen, Modifier.weight(1f))
            TrafficStat("UP", Fmt.speed(state.speedUp), MaskText, Modifier.weight(1f))
            TrafficStat("BLOCK", Fmt.count(state.tunnel.stats.adsBlocked), MaskAccent, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        TrafficGraph(
            down = history.down,
            up = history.up,
            maxSamples = io.wlanmask.app.ui.MainViewModel.GRAPH_SAMPLES,
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("↓ DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = MaskGreen)
            Spacer(Modifier.width(12.dp))
            Text("↑ UPLOAD", style = MaterialTheme.typography.labelSmall, color = MaskText.copy(alpha = 0.65f))
            Spacer(Modifier.weight(1f))
            val peak = maxOf(history.down.maxOrNull() ?: 0L, history.up.maxOrNull() ?: 0L)
            Text("PEAK ${Fmt.speed(peak)}", style = MaterialTheme.typography.labelSmall, color = MaskMuted)
        }
    }
}

@Composable
private fun TrafficStat(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaskMuted)
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NetworkPanel(net: NetSnapshot, showIp: Boolean, onRefresh: () -> Unit) {
    Panel(onClick = onRefresh) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("NETWORK", style = MaterialTheme.typography.labelSmall, color = MaskMuted)
            Spacer(Modifier.weight(1f))
            Text(if (net.loading) "SCANNING…" else "REFRESH", style = MaterialTheme.typography.labelSmall, color = MaskAccent)
        }
        Spacer(Modifier.height(10.dp))
        InfoLine("ISP", if (net.isp.isBlank()) "—" else net.isp)
        InfoLine("PUBLIC IP", if (!showIp) "••• hidden" else if (net.ip.isBlank()) "—" else net.ip)
        InfoLine("LOCATION", listOf(net.city, net.country).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "—" })
        InfoLine("ASN", net.asn.ifBlank { "—" })
    }
}

@Composable
private fun ShieldPanel(
    state: UiState,
    onRunTest: () -> Unit,
    testRunning: Boolean,
    results: List<io.wlanmask.app.diagnostics.CheckResult>,
) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("SHIELD", style = MaterialTheme.typography.labelSmall, color = MaskMuted)
            Spacer(Modifier.weight(1f))
            Text(
                if (testRunning) "RUNNING" else "TEST",
                style = MaterialTheme.typography.labelSmall,
                color = MaskAccent,
                modifier = Modifier.clickable(enabled = !testRunning, onClick = onRunTest),
            )
        }
        Spacer(Modifier.height(10.dp))
        InfoLine(
            "ROUTE",
            state.tunnel.profileSummary.ifBlank { state.settings.summary() },
            valueColor = MaskAccent,
        )
        InfoLine("ADS BLOCKED", Fmt.count(state.tunnel.stats.adsBlocked))
        InfoLine("DNS QUERIES", Fmt.count(state.tunnel.stats.dnsQueries))
        InfoLine("SESSIONS", "${state.tunnel.stats.activeConnections} / ${state.tunnel.stats.connections}")
        InfoLine("UPTIME", Fmt.uptime(state.tunnel.stats.uptimeMs))
        if (results.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            results.forEach { r ->
                InfoLine(
                    r.name,
                    if (r.ok) "${r.detail} · ${r.ms}ms" else r.detail,
                    if (r.ok) MaskGreen else MaskDanger,
                )
            }
        }
    }
}

@Composable
private fun TerminalPreview(state: UiState, onTerminal: () -> Unit) {
    Panel(onClick = onTerminal) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(">_ LIVE", style = MaterialTheme.typography.labelSmall, color = MaskMuted)
            Spacer(Modifier.weight(1f))
            Text("OPEN", style = MaterialTheme.typography.labelSmall, color = MaskAccent)
        }
        Spacer(Modifier.height(8.dp))
        val lines = if (state.settings.liveLog) state.logs.takeLast(3) else state.dnsLog.take(3).map {
            io.wlanmask.app.Logs.Line(it.time, 'D', "DNS", "${it.host} · ${it.outcome.name.lowercase()}")
        }
        if (lines.isEmpty()) {
            Text("no events yet", style = MaterialTheme.typography.bodySmall, color = MaskMuted)
        } else {
            lines.forEach { line ->
                Row(Modifier.padding(vertical = 1.dp)) {
                    Text(
                        "${line.level}",
                        style = MaterialTheme.typography.labelSmall,
                        color = when (line.level) {
                            'E' -> MaskDanger
                            'W' -> MaskWarn
                            else -> MaskMuted
                        },
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "${line.tag}: ${line.msg}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaskText.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaskSurface)
            .border(1.dp, MaskLine, RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
    ) { content() }
}

@Composable
fun InfoLine(label: String, value: String, valueColor: Color = MaskText, onClick: (() -> Unit)? = null) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaskMuted, modifier = Modifier.width(104.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = if (onClick != null) MaskAccent else valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        )
    }
}

@Suppress("unused")
private fun outcomeColor(o: DnsOutcome): Color = when (o) {
    DnsOutcome.DOT -> MaskGreen
    DnsOutcome.DOH -> MaskGreen
    DnsOutcome.CACHE -> MaskText
    DnsOutcome.FALLBACK -> MaskWarn
    DnsOutcome.FAILED -> MaskDanger
    DnsOutcome.BLOCKED -> MaskAccent
}

@Suppress("unused")
private fun emptyStats() = TunnelStats.Snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)


