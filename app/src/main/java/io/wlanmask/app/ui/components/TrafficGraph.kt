package io.wlanmask.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.wlanmask.app.ui.theme.MaskGreen
import io.wlanmask.app.ui.theme.MaskLine
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskText

/**
 * Compact traffic chart for the home dashboard. New samples enter from the left and
 * fill the graph over ~20 seconds. Download is filled green; upload is a thin line.
 */
@Composable
fun TrafficGraph(
    down: List<Long>,
    up: List<Long>,
    modifier: Modifier = Modifier,
    maxSamples: Int = 50,
) {
    val hasData = down.isNotEmpty() || up.isNotEmpty()
    Box(modifier.fillMaxWidth().height(76.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(76.dp)) {
            val w = size.width
            val h = size.height
            val grid = MaskLine.copy(alpha = 0.85f)
            for (i in 1..3) {
                val y = h * i / 4f
                drawLine(grid, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            if (!hasData) return@Canvas

            val peak = maxOf(
                down.maxOrNull() ?: 0L,
                up.maxOrNull() ?: 0L,
                1L,
            ).toFloat()
            val span = (maxSamples - 1).coerceAtLeast(1).toFloat()
            val stepX = w / span
            val top = 3.dp.toPx()
            val usable = h - top - 2.dp.toPx()

            fun yFor(v: Long): Float = h - 2.dp.toPx() - (v / peak) * usable

            fun linePath(values: List<Long>): Path {
                val path = Path()
                values.forEachIndexed { i, v ->
                    val x = (i * stepX).coerceAtMost(w)
                    val y = yFor(v)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                return path
            }

            if (down.isNotEmpty()) {
                val line = linePath(down)
                val area = Path()
                area.moveTo(0f, h)
                down.forEachIndexed { i, v ->
                    area.lineTo((i * stepX).coerceAtMost(w), yFor(v))
                }
                area.lineTo(((down.size - 1) * stepX).coerceAtMost(w), h)
                area.close()
                drawPath(
                    area,
                    Brush.verticalGradient(
                        colors = listOf(MaskGreen.copy(alpha = 0.26f), Color.Transparent),
                        startY = 0f,
                        endY = h,
                    ),
                )
                drawPath(
                    line,
                    MaskGreen,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                val lx = ((down.size - 1) * stepX).coerceAtMost(w)
                drawCircle(MaskGreen, radius = 3.dp.toPx(), center = Offset(lx, yFor(down.last())))
            }
            if (up.isNotEmpty()) {
                drawPath(
                    linePath(up),
                    MaskText.copy(alpha = 0.72f),
                    style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        if (!hasData) {
            Text(
                "WAITING FOR TRAFFIC",
                style = MaterialTheme.typography.labelSmall,
                color = MaskMuted.copy(alpha = 0.75f),
            )
        }
    }
}
