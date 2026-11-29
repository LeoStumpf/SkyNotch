package io.github.leostumpf.staralarm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.leostumpf.staralarm.sky.FieldOfView
import io.github.leostumpf.staralarm.sky.Sighting

val SeriesColors = listOf(
    Color(0xFFFFD166), Color(0xFF8AB4FF), Color(0xFFFF8FA3), Color(0xFF7BE0AD),
    Color(0xFFC9A0FF), Color(0xFFFFA45C), Color(0xFF5ED3F3), Color(0xFFE6E6E6),
)

/**
 * Panorama „Blick vom Balkon“: waagerecht Himmelsrichtung, senkrecht Höhe über dem Horizont.
 * Das helle Feld ist dein Sichtfeld; Linien zeigen die Bahnen der Objekte durch die Nacht, Punkte die beste Zeit.
 */
@Composable
fun SkyChart(fov: FieldOfView, sightings: List<Sighting>, modifier: Modifier = Modifier, red: Boolean = false) {
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val grid = scheme.onSurfaceVariant.copy(alpha = 0.35f)
    val label = TextStyle(color = scheme.onSurfaceVariant, fontSize = 10.sp)
    val fovFill = scheme.primary.copy(alpha = 0.13f)
    val fovEdge = scheme.primary.copy(alpha = 0.7f)

    // Anzeigebereich: Sichtfeld plus Rand, max. 360°
    val margin = 25.0
    val span = (fov.azSpan + 2 * margin).coerceAtMost(360.0)
    val left = if (span >= 360.0) FieldOfView.norm(fov.azFrom + fov.azSpan / 2 - 180) else FieldOfView.norm(fov.azFrom - margin)

    Canvas(modifier.fillMaxWidth().height(190.dp)) {
        val padL = 26.dp.toPx()
        val padB = 16.dp.toPx()
        val w = size.width - padL
        val h = size.height - padB
        fun x(az: Double): Float? {
            val rel = FieldOfView.norm(az - left)
            return if (rel > span) null else padL + (rel / span * w).toFloat()
        }
        fun y(alt: Double) = (h - (alt.coerceIn(0.0, 90.0) / 90.0 * h)).toFloat()

        // Sichtfeld
        val fx0 = x(fov.azFrom) ?: padL
        val fx1 = x(fov.azTo) ?: (padL + w)
        drawRect(fovFill, Offset(fx0, y(fov.altMax)), Size(fx1 - fx0, y(fov.altMin) - y(fov.altMax)))
        drawRect(fovEdge, Offset(fx0, y(fov.altMax)), Size(fx1 - fx0, y(fov.altMin) - y(fov.altMax)), style = Stroke(1.dp.toPx()))

        // Raster
        for (alt in listOf(0, 30, 60, 90)) {
            drawLine(grid, Offset(padL, y(alt.toDouble())), Offset(padL + w, y(alt.toDouble())), 1f)
            drawText(measurer, "$alt°", Offset(0f, y(alt.toDouble()) - 6.dp.toPx()), label)
        }
        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
        for (az in 0 until 360 step 45) {
            val px = x(az.toDouble()) ?: continue
            drawLine(grid, Offset(px, 0f), Offset(px, h), 1f, pathEffect = dash)
            drawText(measurer, FieldOfView.compass(az.toDouble()), Offset(px - 6.dp.toPx(), h + 2.dp.toPx()), label)
        }

        // Bahnen
        sightings.forEachIndexed { i, s ->
            val color = if (red) Color(0xFFFF5A4F) else SeriesColors[i % SeriesColors.size]
            drawTrack(s, color, ::x, ::y)
            val bx = x(s.bestAz) ?: return@forEachIndexed
            val by = y(s.bestAlt)
            drawCircle(color, 4.dp.toPx(), Offset(bx, by))
            drawText(measurer, s.title.substringBefore(" ("), Offset(bx + 5.dp.toPx(), by - 14.dp.toPx()),
                TextStyle(color = color, fontSize = 10.sp))
        }
    }
}

private fun DrawScope.drawTrack(s: Sighting, color: Color, x: (Double) -> Float?, y: (Double) -> Float) {
    if (s.track.size < 2) return
    val path = Path()
    var open = false
    var lastX = 0f
    for (p in s.track) {
        val px = x(p.az)
        if (px == null || p.alt < 0 || (open && kotlin.math.abs(px - lastX) > size.width / 3)) {
            open = false
            if (px == null) continue
        }
        if (!open) path.moveTo(px, y(p.alt)) else path.lineTo(px, y(p.alt))
        open = true
        lastX = px
    }
    drawPath(path, color.copy(alpha = 0.75f), style = Stroke(1.6.dp.toPx()))
}
