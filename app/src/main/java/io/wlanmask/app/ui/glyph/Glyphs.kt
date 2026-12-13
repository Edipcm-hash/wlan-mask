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
 * The W-Lan//Mask mark: a half Wi-Fi signal on the left, a half dagger on the right.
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
        val cx = w * 0.30f
        val cy = h * 0.78f
        val stroke = w * 0.055f

        // --- Wi-Fi: three arcs, upper-left quarter only ------------------
        for (i in 0..2) {
            val radius = w * (0.10f + i * 0.105f)
            drawArc(
                color = if (i == 2) accent else color,
                startAngle = 180f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(cx - radius, cy - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        // emitter dot
        drawCircle(color = color, radius = stroke * 0.9f, center = Offset(cx, cy))

        // --- dagger: blade down, guard across, pommel up -----------------
        val bx = w * 0.70f
        val bladeTop = h * 0.14f
        val bladeTip = h * 0.80f
        val bladeHalf = w * 0.035f
        val blade = Path().apply {
            moveTo(bx - bladeHalf, bladeTop)
            lineTo(bx + bladeHalf, bladeTop)
            lineTo(bx + bladeHalf * 0.55f, bladeTip)
            lineTo(bx - bladeHalf * 0.55f, bladeTip)
            close()
        }
        drawPath(blade, color = color)

        // guard
        drawLine(
            color = accent,
            start = Offset(bx - w * 0.13f, h * 0.18f),
            end = Offset(bx + w * 0.13f, h * 0.18f),
            strokeWidth = stroke * 0.9f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        // grip
        drawLine(
            color = color,
            start = Offset(bx, h * 0.05f),
            end = Offset(bx, h * 0.18f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        // pommel
        drawCircle(color = accent, radius = stroke * 0.85f, center = Offset(bx, h * 0.045f))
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
