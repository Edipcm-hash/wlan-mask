package io.wlanmask.app.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.background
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

/** Full-screen live terminal: every packet-path event, colour-coded, auto-scrolling. */
@Composable
fun TerminalScreen(
    lines: List<Logs.Line>,
    onBack: () -> Unit,
    onClear: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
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
        Box(
            Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .background(MaskSurface)
                .padding(10.dp),
        ) {
            if (lines.isEmpty()) {
                Text("waiting for events…", style = MaterialTheme.typography.bodySmall, color = MaskMuted)
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(lines) { i, line ->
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


