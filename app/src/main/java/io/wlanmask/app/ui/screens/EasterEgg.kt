package io.wlanmask.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import io.wlanmask.app.R
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskGreen

/**
 * Easter egg: hold the connect ring for five seconds. Everything goes dark, then
 * the Enigmatriz ASCII-01 poster (a colourful two-figure ASCII artwork) with
 * "STAY SAFE" underneath.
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
            Image(
                painter = painterResource(R.drawable.easter_egg_ascii),
                contentDescription = "ASCII art: two figures — Enigmatriz ASCII 01",
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp)),
                contentScale = ContentScale.Fit,
            )
            Spacer(Modifier.height(22.dp))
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

