package io.wlanmask.app.ui.screens

import android.text.format.DateFormat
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.wlanmask.app.Logs
import io.wlanmask.app.ui.screenInsets
import io.wlanmask.app.ui.theme.MaskAccent
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskDanger
import io.wlanmask.app.ui.theme.MaskGreen
import io.wlanmask.app.ui.theme.MaskLine
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskSurface
import io.wlanmask.app.ui.theme.MaskText
import io.wlanmask.app.ui.theme.MaskWarn

/** Which subset of the live log the terminal should show. */
enum class LogFilter(val label: String) { ALL("ALL"), DNS("DNS"), NET("NET"), WARN("WARN") }

/** Pure filter used by the terminal UI and covered by unit tests. */
fun filterLogs(lines: List<Logs.Line>, filter: LogFilter): List<Logs.Line> = when (filter) {
    LogFilter.ALL -> lines
    LogFilter.DNS -> lines.filter { it.tag == "Dns" }
    LogFilter.NET -> lines.filter { it.tag in NET_TAGS }
    LogFilter.WARN -> lines.filter { it.level == 'W' || it.level == 'E' }
}

private val NET_TAGS = setOf("Tcp", "Udp", "Core", "Split", "Net")

/** Full-screen live terminal: every packet-path event, colour-coded, auto-scrolling. */
@Composable
fun TerminalScreen(
    lines: List<Logs.Line>,
    onBack: () -> Unit,
    onClear: () -> Unit,
) {
    var filter by remember { mutableStateOf(LogFilter.ALL) }
    var follow by remember { mutableStateOf(true) }
    val visible = remember(lines, filter) { filterLogs(lines, filter) }
    val listState = rememberLazyListState()
    LaunchedEffect(visible.size, filter, follow) {
        if (follow && visible.isNotEmpty()) listState.scrollToItem(visible.size - 1)
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaskBg)
            .screenInsets()
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("< BACK", style = MaterialTheme.typography.labelSmall, color = MaskMuted, modifier = Modifier.clickable(onClick = onBack))
            Spacer(Modifier.weight(1f))
            Text("TERMINAL", style = MaterialTheme.typography.labelSmall, color = MaskText)
            Spacer(Modifier.width(16.dp))
            Text("CLEAR", style = MaterialTheme.typography.labelSmall, color = MaskAccent, modifier = Modifier.clickable(onClick = onClear))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            LogFilter.entries.forEach { f ->
                FilterChip(f, selected = f == filter) { filter = f }
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (follow) "● FOLLOW" else "FOLLOW OFF",
                style = MaterialTheme.typography.labelSmall,
                color = if (follow) MaskGreen else MaskMuted,
                modifier = Modifier
                    .clickable { follow = !follow }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(MaskSurface)
                .padding(10.dp),
        ) {
            if (lines.isEmpty()) {
                Text("waiting for events…", style = MaterialTheme.typography.bodySmall, color = MaskMuted)
            } else if (visible.isEmpty()) {
                Text("no events for this filter", style = MaterialTheme.typography.bodySmall, color = MaskMuted)
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(visible) { i, line ->
                        Row(Modifier.padding(vertical = 1.dp)) {
                            Text(
                                "%03d".format(i + 1),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaskLine,
                                modifier = Modifier.width(34.dp),
                            )
                            Text(
                                DateFormat.format("HH:mm:ss", line.time).toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaskMuted,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                line.level.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = when (line.level) {
                                    'E' -> MaskDanger
                                    'W' -> MaskWarn
                                    'I' -> MaskGreen
                                    else -> MaskMuted
                                },
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${line.tag} · ${line.msg}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaskText.copy(alpha = 0.85f),
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FilterChip(filter: LogFilter, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) MaskAccent else MaskSurface)
            .border(1.dp, if (selected) MaskAccent else MaskLine, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            filter.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaskText else MaskMuted,
        )
    }
}
