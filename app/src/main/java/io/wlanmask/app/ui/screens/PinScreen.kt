package io.wlanmask.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.wlanmask.app.ui.glyph.DotMatrixText
import io.wlanmask.app.ui.glyph.GlyphLogo
import io.wlanmask.app.ui.screenInsets
import io.wlanmask.app.ui.theme.MaskAccent
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskLine
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskSurface
import io.wlanmask.app.ui.theme.MaskText
import kotlinx.coroutines.delay

/** Full-screen app lock. Numeric only, no keyboard, no hints about the PIN. */
@Composable
fun PinScreen(
    error: Boolean,
    onUnlock: (String) -> Unit,
    onClearError: () -> Unit,
    onChangePin: (() -> Unit)? = null,
) {
    var pin by remember { mutableStateOf("") }
    var shake by remember { mutableStateOf(0) }
    val scale by animateFloatAsState(if (error) 0.96f else 1f, tween(120), label = "shake")

    LaunchedEffect(error) {
        if (error) {
            shake++
            delay(450)
            pin = ""
            onClearError()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaskBg)
            .screenInsets()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(64.dp))
        GlyphLogo(size = 72.dp, color = MaskText, accent = MaskAccent)
        Spacer(Modifier.height(18.dp))
        DotMatrixText("LOCKED", cell = 2.6.dp, gap = 1.6.dp, color = MaskText)
        Spacer(Modifier.height(6.dp))
        Text("W-LAN//MASK", style = MaterialTheme.typography.labelSmall, color = MaskMuted)

        Spacer(Modifier.height(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(6) { i ->
                val filled = i < pin.length
                Box(
                    Modifier
                        .size(if (filled) 11.dp else 9.dp)
                        .clip(CircleShape)
                        .background(if (filled) MaskAccent else MaskLine),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (error) "WRONG PIN" else " ",
            style = MaterialTheme.typography.labelSmall,
            color = if (error) MaskAccent else MaskMuted,
        )

        Spacer(Modifier.height(36.dp))
        Column(Modifier.scale(scale), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("123", "456", "789", "*0#").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    row.forEach { ch ->
                        KeypadKey(ch) {
                            when (ch) {
                                '*' -> pin = ""
                                '#' -> if (pin.length in 4..8) onUnlock(pin)
                                else -> if (pin.length < 8) pin += ch
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "ENTER · 4-8 DIGITS",
            style = MaterialTheme.typography.labelSmall,
            color = MaskMuted,
        )
        Spacer(Modifier.weight(1f))
        if (onChangePin != null) {
            Text(
                "CHANGE PIN",
                style = MaterialTheme.typography.labelSmall,
                color = MaskMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onChangePin)
                    .padding(16.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun KeypadKey(label: Char, onClick: () -> Unit) {
    Box(
        Modifier
            .size(74.dp)
            .clip(CircleShape)
            .background(MaskSurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (label == '#') "OK" else label.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = if (label == '#') MaskAccent else MaskText,
            fontFamily = FontFamily.Monospace,
        )
    }
}

/** Setup / change PIN dialog body (used from settings). */
@Composable
fun PinSetupPanel(onSave: (String) -> Unit, onCancel: () -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (stage == 0) "CHOOSE A PIN" else "REPEAT THE PIN",
            style = MaterialTheme.typography.labelSmall,
            color = MaskMuted,
        )
        Spacer(Modifier.height(10.dp))
        DotMatrixText(
            if (stage == 0) first.replace(Regex("."), "•") else second.replace(Regex("."), "•"),
            cell = 3.dp,
            gap = 2.dp,
            color = MaskText,
        )
        Spacer(Modifier.height(8.dp))
        if (error != null) Text(error!!, style = MaterialTheme.typography.labelSmall, color = MaskAccent)
        Spacer(Modifier.height(10.dp))
        listOf("123", "456", "789", "*0#").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                row.forEach { ch ->
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(MaskSurface)
                            .clickable {
                                val cur = if (stage == 0) first else second
                                when (ch) {
                                    '*' -> if (stage == 0) first = "" else second = ""
                                    '#' -> {
                                        if (stage == 0) {
                                            if (first.length in 4..8) {
                                                stage = 1
                                                error = null
                                            } else {
                                                error = "AT LEAST 4 DIGITS"
                                            }
                                        } else if (second == first) {
                                            onSave(first)
                                        } else {
                                            error = "MISMATCH"
                                            second = ""
                                        }
                                    }
                                    else -> {
                                        if (cur.length < 8) {
                                            if (stage == 0) first += ch else second += ch
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (ch == '#') "OK" else ch.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (ch == '#') MaskAccent else MaskText,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "CANCEL",
            style = MaterialTheme.typography.labelSmall,
            color = MaskMuted,
            modifier = Modifier.clickable(onClick = onCancel).padding(12.dp),
        )
    }
}


