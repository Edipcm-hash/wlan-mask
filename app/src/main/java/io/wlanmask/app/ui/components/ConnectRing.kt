package io.wlanmask.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.wlanmask.app.R
import io.wlanmask.app.state.ConnectionState
import io.wlanmask.app.ui.glyph.DotMatrixText
import io.wlanmask.app.ui.theme.MaskAccent
import io.wlanmask.app.ui.theme.MaskGreen
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The signature control: a dotted ring around a dot-matrix label.
 *
 * Tap toggles the tunnel. Holding for [secretHoldMs] reveals the ASCII-art easter egg;
 * a short release after the timer fires is swallowed so the tunnel does not toggle.
 */
@Composable
fun RingConnectButton(
    connection: ConnectionState,
    onToggle: () -> Unit,
    onSecret: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 210,
    secretHoldMs: Long = 5000L,
) {
    val ringColor by animateColorAsState(
        when (connection) {
            ConnectionState.CONNECTED -> MaskGreen
            ConnectionState.CONNECTING -> MaskAccent
            ConnectionState.ERROR -> Color(0xFFFF3B5C)
            else -> MaskMuted
        },
        tween(400),
        label = "ring",
    )
    val glow by animateFloatAsState(
        if (connection == ConnectionState.CONNECTED) 1f else 0.45f,
        tween(600),
        label = "glow",
    )
    // The animation exists only while connected/connecting: an idle ring costs no frames.
    val spinAngle = if (connection == ConnectionState.CONNECTED || connection == ConnectionState.CONNECTING) {
        val spinTransition = rememberInfiniteTransition(label = "ring-spin")
        val spin by spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing)),
            label = "spin",
        )
        if (connection == ConnectionState.CONNECTED) spin else spin * 4f
    } else {
        0f
    }
    var pressed by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableStateOf(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val controlDescription = stringResource(
        if (connection == ConnectionState.CONNECTED) R.string.cd_disconnect else R.string.cd_connect,
    )
    val pressScale by animateFloatAsState(if (pressed) 0.965f else 1f, tween(110), label = "press")
    var holdJob = remember { mutableStateOf<Job?>(null) }
    var secretFired = remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .semantics { contentDescription = controlDescription }
            .pointerInput(connection) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    secretFired.value = false
                    holdProgress = 0f
                    val start = System.currentTimeMillis()
                    val ticker = scope.launch {
                        while (secretFired.value.not()) {
                            val elapsed = System.currentTimeMillis() - start
                            holdProgress = (elapsed.toFloat() / secretHoldMs).coerceIn(0f, 1f)
                            if (elapsed >= secretHoldMs && !secretFired.value) {
                                secretFired.value = true
                                pressed = false
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSecret()
                                break
                            }
                            delay(50)
                        }
                    }
                    holdJob.value = ticker
                    val up = waitForUpOrCancellationCompat()
                    pressed = false
                    ticker.cancel()
                    holdProgress = 0f
                    if (up != null && !secretFired.value) {
                        onToggle()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size.dp)) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val dots = 60
            val head = (spinAngle / (360f / dots)).toInt()
            for (i in 0 until dots) {
                val angle = Math.toRadians((360.0 / dots) * i)
                val r = radius * 0.92f
                val p = Offset(
                    center.x + (Math.cos(angle) * r).toFloat(),
                    center.y + (Math.sin(angle) * r).toFloat(),
                )
                val active: Boolean
                val comet: Float
                when (connection) {
                    ConnectionState.CONNECTED -> {
                        active = true
                        val distance = ((i - head) % dots + dots) % dots
                        comet = if (distance < 15) 1f - distance / 15f else 0f
                    }
                    ConnectionState.CONNECTING -> {
                        val phase = ((i - head) % 6 + 6) % 6
                        active = phase < 3
                        comet = if (active) 0.55f else 0f
                    }
                    else -> {
                        active = i % 6 == 0
                        comet = 0f
                    }
                }
                val alpha = when (connection) {
                    ConnectionState.CONNECTED -> (0.35f + 0.65f * comet) * glow
                    ConnectionState.CONNECTING -> if (active) 0.95f else 0.16f
                    else -> if (active) 0.55f else 0.18f
                }
                val radius = when {
                    connection == ConnectionState.CONNECTED -> (2.2f + 1.4f * comet).dp.toPx()
                    active -> 2.6.dp.toPx()
                    else -> 1.6.dp.toPx()
                }
                drawCircle(
                    color = ringColor.copy(alpha = alpha.coerceIn(0f, 1f)),
                    radius = radius,
                    center = p,
                )
            }
            drawCircle(ringColor.copy(alpha = 0.10f), radius * 0.72f, center)
            drawCircle(
                ringColor.copy(alpha = 0.55f), radius * 0.72f, center,
                style = Stroke(width = 1.dp.toPx()),
            )
            // hold progress arc
            if (holdProgress > 0f) {
                drawArc(
                    color = MaskAccent,
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * 0.86f, center.y - radius * 0.86f),
                    size = androidx.compose.ui.geometry.Size(radius * 1.72f, radius * 1.72f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            if (pressed) drawCircle(ringColor.copy(alpha = 0.16f), radius * 0.80f, center)
            for (deg in listOf(0, 90, 180, 270)) {
                val a = Math.toRadians(deg.toDouble())
                val r1 = radius * 0.80f
                val r2 = radius * 0.88f
                drawLine(
                    color = ringColor.copy(alpha = 0.8f),
                    start = Offset(center.x + (Math.cos(a) * r1).toFloat(), center.y + (Math.sin(a) * r1).toFloat()),
                    end = Offset(center.x + (Math.cos(a) * r2).toFloat(), center.y + (Math.sin(a) * r2).toFloat()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DotMatrixText(
                text = when (connection) {
                    ConnectionState.CONNECTED -> "ON"
                    ConnectionState.CONNECTING -> "SYNC"
                    ConnectionState.ERROR -> "ERR"
                    else -> "OFF"
                },
                cell = 5.dp,
                gap = 2.dp,
                color = ringColor,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = when (connection) {
                    ConnectionState.CONNECTED -> "TAP TO DISCONNECT"
                    ConnectionState.CONNECTING -> "ESTABLISHING"
                    ConnectionState.ERROR -> "TAP TO RETRY"
                    else -> "TAP TO CONNECT"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaskText.copy(alpha = 0.55f),
            )
        }
    }
}

/** Waits for release; returns the up change or null when the gesture was cancelled. */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.waitForUpOrCancellationCompat(): androidx.compose.ui.input.pointer.PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull() ?: return null
        if (change.changedToUpIgnoreConsumed()) {
            change.consume()
            return change
        }
        if (event.changes.any { it.isConsumed }) return null
    }
}

