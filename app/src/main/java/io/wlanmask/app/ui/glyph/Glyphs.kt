package io.wlanmask.app.ui.glyph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.asin

/** Renders text as a real dot-matrix made of tiny rounded cells. */
@Composable
fun DotMatrixText(
    text: String,
    modifier: Modifier = Modifier,
    cell: Dp = 2.dp,
    gap: Dp = 1.dp,
    color: Color = Color.White,
    dimColor: Color = Color.White.copy(alpha = 0.12f),
) {
    val rows = DotMatrix.rasterize(text)
    if (rows.isEmpty()) return
    val widthCells = rows[0].size
    val step = cell + gap
    Box(modifier) {
        Canvas(
            modifier = Modifier.size(
                width = step * (widthCells - 1) + cell,
                height = step * (DotMatrix.GLYPH_H - 1) + cell,
            ),
        ) {
            val c = cell.toPx()
            val g = gap.toPx()
            val s = c + g
            for (r in rows.indices) {
                for (col in rows[r].indices) {
                    val on = rows[r][col]
                    if (!on) continue
                    drawCircle(
                        color = color,
                        radius = c / 2f,
                        center = Offset(col * s + c / 2f, r * s + c / 2f),
                    )
                }
            }
        }
    }
}

/** Same matrix but every cell is drawn (off cells faintly), like a real LED panel. */
@Composable
fun DotPanelText(
    text: String,
    modifier: Modifier = Modifier,
    cell: Dp = 2.dp,
    gap: Dp = 1.dp,
    color: Color = Color.White,
    offColor: Color = Color.White.copy(alpha = 0.06f),
) {
    val rows = DotMatrix.rasterize(text)
    if (rows.isEmpty()) return
    val widthCells = rows[0].size
    val step = cell + gap
    Canvas(
        modifier = modifier.size(
            width = step * (widthCells - 1) + cell,
            height = step * (DotMatrix.GLYPH_H - 1) + cell,
        ),
    ) {
        val c = cell.toPx()
        val s = (cell + gap).toPx()
        for (r in rows.indices) {
            for (col in rows[r].indices) {
                drawCircle(
                    color = if (rows[r][col]) color else offColor,
                    radius = c / 2f,
                    center = Offset(col * s + c / 2f, r * s + c / 2f),
                )
            }
        }
    }
}

/**
 * The W-Lan//Mask mark: a full Wi-Fi fan with a vertical sword passing through its centre.
 * The arcs split cleanly around the blade, so the sword reads even at launcher-icon size.
 * Drawn as pure vectors so it stays crisp at every size.
 */
@Composable
fun GlyphLogo(
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    color: Color = Color.White,
    accent: Color = Color(0xFFD71921),
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.50f
        val cy = h * 0.76f
        val stroke = w * 0.055f
        val bladeHalf = w * 0.045f
        val gapHalf = bladeHalf + w * 0.012f

        // --- Wi-Fi: a wide fan of three arcs, split around the blade -----
        val radii = floatArrayOf(0.16f, 0.27f, 0.38f)
        for (i in radii.indices) {
            val radius = w * radii[i]
            val gapDeg = Math.toDegrees(
                asin((gapHalf / radius).coerceIn(0f, 1f).toDouble()),
            ).toFloat()
            val sweep = 55f - gapDeg
            if (sweep <= 0f) continue
            val arcColor = if (i == radii.lastIndex) accent else color
            val topLeft = Offset(cx - radius, cy - radius)
            val arcSize = Size(radius * 2, radius * 2)
            // Left half: 215° → (270° - gap); right half: (270° + gap) → 325°.
            drawArc(
                color = arcColor,
                startAngle = 215f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
            drawArc(
                color = arcColor,
                startAngle = 270f + gapDeg,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }

        // --- vertical sword: point down, red guard, pommel up ------------
        val bladeTop = h * 0.21f
        val bladeMid = h * 0.78f
        val bladeTip = h * 0.89f
        val blade = Path().apply {
            moveTo(cx - bladeHalf, bladeTop)
            lineTo(cx + bladeHalf, bladeTop)
            lineTo(cx + bladeHalf * 0.62f, bladeMid)
            lineTo(cx, bladeTip)
            lineTo(cx - bladeHalf * 0.62f, bladeMid)
            close()
        }
        // grip
        drawLine(
            color = color,
            start = Offset(cx, h * 0.055f),
            end = Offset(cx, h * 0.195f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        // pommel
        drawCircle(color = accent, radius = stroke * 0.85f, center = Offset(cx, h * 0.045f))
        // blade, then the red guard across its root
        drawPath(blade, color = color)
        drawLine(
            color = accent,
            start = Offset(cx - w * 0.17f, h * 0.205f),
            end = Offset(cx + w * 0.17f, h * 0.205f),
            strokeWidth = stroke * 0.95f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}

/** Small decorative glyph row used as a divider. */
@Composable
fun DotRow(count: Int = 24, modifier: Modifier = Modifier, color: Color = Color.White.copy(alpha = 0.2f)) {
    Canvas(modifier.size(width = 2.dp * count * 2, height = 2.dp)) {
        val step = size.width / count
        for (i in 0 until count) drawCircle(color = color, radius = 1.dp.toPx() / 2, center = Offset(step * i + step / 2, size.height / 2))
    }
}

/** Column wrapper that keeps the dot-matrix text baseline tidy. */
@Composable
fun DotLabel(text: String, modifier: Modifier = Modifier, color: Color = Color.White.copy(alpha = 0.5f)) {
    Column(modifier) { DotMatrixText(text, cell = 1.dp, gap = 1.dp, color = color) }
}
