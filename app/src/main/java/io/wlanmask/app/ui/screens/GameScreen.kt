package io.wlanmask.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.wlanmask.app.content.ColorGame
import io.wlanmask.app.ui.glyph.DotMatrixText
import io.wlanmask.app.ui.screenInsets
import io.wlanmask.app.ui.theme.MaskAccent
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskLine
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskSurface
import io.wlanmask.app.ui.theme.MaskText
import kotlinx.coroutines.delay

/** "PLAY WITH ME": tap the blue ball before the timer runs out. Speeds up every round. */
@Composable
fun GameScreen(onBack: () -> Unit) {
    val game = remember { ColorGame() }
    var state by remember { mutableStateOf(game.start()) }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(100)
            state = game.tick(state)
            tick++
        }
    }

    val remaining = game.remainingMs(state)
    val progress = (remaining.toFloat() / state.roundDurationMs).coerceIn(0f, 1f)
    val pulse by animateFloatAsState(if (state.gameOver) 1f else 0.98f, tween(200), label = "pulse")

    Column(
        Modifier
            .fillMaxSize()
            .background(MaskBg)
            .screenInsets()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("< BACK", style = MaterialTheme.typography.labelSmall, color = MaskMuted, modifier = Modifier.clickable(onClick = onBack))
            Spacer(Modifier.weight(1f))
            Text("PLAY WITH ME", style = MaterialTheme.typography.labelSmall, color = MaskText)
        }
        Spacer(Modifier.height(26.dp))
        Text("TAP THE", style = MaterialTheme.typography.labelSmall, color = MaskMuted)
        Spacer(Modifier.height(8.dp))
        DotMatrixText(
            state.target.name,
            cell = 4.dp,
            gap = 2.5.dp,
            color = Color(state.target.argb),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "ROUND ${state.round} · ${state.score} PTS · BEST ${state.best}",
            style = MaterialTheme.typography.labelSmall,
            color = MaskMuted,
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaskLine),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress)
                    .height(4.dp)
                    .background(if (progress < 0.25f) MaskAccent else MaskText),
            )
        }
        Spacer(Modifier.height(26.dp))

        if (state.gameOver) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                DotMatrixText("${state.score}", cell = 5.dp, gap = 3.dp, color = MaskAccent)
                Spacer(Modifier.height(10.dp))
                Text(state.message, style = MaterialTheme.typography.labelSmall, color = MaskMuted)
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaskAccent, RoundedCornerShape(10.dp))
                        .clickable { state = game.start() }
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                ) { Text("PLAY AGAIN", style = MaterialTheme.typography.labelSmall, color = MaskAccent) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (state.balls.size <= 4) 2 else if (state.balls.size <= 9) 3 else 4),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(state.balls) { ball ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .scale(pulse)
                            .clip(CircleShape)
                            .background(Color(ball.color.argb))
                            .clickable { state = game.tap(state, ball.id) },
                        contentAlignment = Alignment.Center,
                    ) {}
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "TAP THE MATCHING COLOR · IT GETS FASTER",
            style = MaterialTheme.typography.labelSmall,
            color = MaskMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
    }
}


