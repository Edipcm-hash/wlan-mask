package io.wlanmask.app.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Android 15 (targetSdk 35+) enforces edge-to-edge: the app draws under the status and
 * navigation bars. Every screen therefore has to apply window insets explicitly, otherwise
 * the top row lands under the clock and becomes untappable.
 */
object EdgeToEdge {
    fun configure(activity: ComponentActivity) {
        activity.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
    }
}

/** Safe-drawing padding for scrollable screens (status + nav bar). */
@Composable
fun Modifier.screenInsets(): Modifier = this
    .statusBarsPadding()
    .navigationBarsPadding()

/** Insets for full-screen overlays that must keep content off the bars. */
@Composable
fun safeDrawingPaddingValues() = WindowInsets.safeDrawing.asPaddingValues()

@Composable
fun Modifier.overlayInsets(): Modifier = this
    .statusBarsPadding()
    .navigationBarsPadding()

