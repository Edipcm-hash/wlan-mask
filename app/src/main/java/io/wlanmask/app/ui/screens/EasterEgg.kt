package io.wlanmask.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.wlanmask.app.content.PirateArt
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskGreen

/**
 * Easter egg: hold the connect ring for five seconds. Everything goes dark, then
 * crossed swords behind a patched pirate head and "STAY SAFE" in ASCII.
 */
@Composable
fun EasterEggOverlay(onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .clickable(onClick = onDismiss)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = PirateArt.SCENE.joinToString("\n"),
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.sp,
                ),
                color = MaskGreen,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            // The slogan is rendered with the dot-matrix font so it stays legible
            // even when the device's monospace metrics are unusual.
            io.wlanmask.app.ui.glyph.DotMatrixText(
                "STAY SAFE",
                cell = 2.6.dp,
                gap = 1.8.dp,
                color = MaskGreen,
            )
            Spacer(Modifier.height(6.dp))
            io.wlanmask.app.ui.glyph.DotMatrixText(
                "SEE YOU ON THE OTHER SIDE",
                cell = 1.1.dp,
                gap = 1.1.dp,
                color = MaskGreen.copy(alpha = 0.45f),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                "TAP ANYWHERE TO RETURN",
                style = MaterialTheme.typography.labelSmall,
                color = MaskGreen.copy(alpha = 0.6f),
            )
        }
    }
}


