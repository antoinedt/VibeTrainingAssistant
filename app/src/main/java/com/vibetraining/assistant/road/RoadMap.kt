package com.vibetraining.assistant.road

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.vibetraining.assistant.ui.theme.Barlow
import com.vibetraining.assistant.ui.theme.Lake
import kotlin.math.cos

/** A small map of the Great Lakes with the road from Montréal to Grant Park. */
private object Geo {
    const val LON_MIN = -88.4
    const val LON_MAX = -73.2
    const val LAT_MIN = 41.2
    const val LAT_MAX = 46.3
    val K = cos(Math.toRadians(43.7))
    val W = (LON_MAX - LON_MIN) * K
    const val H = LAT_MAX - LAT_MIN
    val RATIO = (W / H).toFloat()

    // lon, lat pairs, roughly traced.
    val ontario = listOf(-79.8 to 43.3, -79.4 to 43.62, -78.8 to 43.85, -78.0 to 43.95, -77.5 to 43.95, -77.0 to 44.05,
        -76.5 to 44.2, -76.2 to 44.15, -76.0 to 43.95, -76.2 to 43.6, -76.6 to 43.38, -77.6 to 43.25, -78.5 to 43.37, -79.2 to 43.2)
    val erie = listOf(-83.45 to 42.05, -82.6 to 42.0, -81.6 to 42.65, -80.6 to 42.6, -80.0 to 42.8, -79.1 to 42.88,
        -78.9 to 42.8, -79.8 to 42.35, -80.6 to 42.1, -81.5 to 41.75, -82.5 to 41.5, -83.3 to 41.7)
    val stClair = listOf(-82.9 to 42.35, -82.5 to 42.35, -82.4 to 42.55, -82.75 to 42.65, -82.95 to 42.5)
    val huron = listOf(-82.4 to 43.0, -82.0 to 43.3, -81.7 to 43.9, -81.7 to 44.5, -81.3 to 45.25, -80.9 to 44.75,
        -80.1 to 44.5, -79.9 to 44.8, -80.0 to 45.2, -80.6 to 45.8, -81.5 to 46.05, -82.5 to 46.15, -83.5 to 46.1,
        -84.0 to 46.0, -84.6 to 45.85, -84.3 to 45.4, -83.4 to 45.0, -83.3 to 44.4, -83.9 to 43.9, -83.6 to 43.6,
        -82.9 to 44.05, -82.5 to 43.5)
    val michigan = listOf(-87.5 to 41.65, -87.0 to 41.7, -86.5 to 42.1, -86.2 to 42.7, -86.25 to 43.6, -86.5 to 44.2,
        -86.1 to 44.9, -85.6 to 45.15, -85.0 to 45.7, -84.8 to 45.85, -85.4 to 46.0, -86.3 to 45.9, -87.0 to 45.7,
        -87.6 to 45.1, -87.5 to 44.6, -87.9 to 43.6, -87.85 to 42.5, -87.65 to 41.9)
    val stLawrence = listOf(-76.2 to 44.2, -75.5 to 44.7, -74.7 to 45.02, -74.0 to 45.35, -73.5 to 45.55, -73.2 to 45.75)
}

@Composable
fun RoadMap(mapKm: Double, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val water = Color(0xFF1B3D5C)
    val labelStyle = TextStyle(color = Lake.Muted, fontSize = 11.sp, fontFamily = Barlow, fontWeight = FontWeight.SemiBold)
    val goalStyle = labelStyle.copy(color = Lake.Text, fontSize = 12.sp)
    Canvas(modifier.fillMaxWidth().aspectRatio(Geo.RATIO)) {
        fun p(lon: Double, lat: Double) = Offset(
            ((lon - Geo.LON_MIN) * Geo.K / Geo.W * size.width).toFloat(),
            ((Geo.LAT_MAX - lat) / Geo.H * size.height).toFloat(),
        )
        fun poly(pts: List<Pair<Double, Double>>, close: Boolean) = Path().apply {
            pts.forEachIndexed { i, (lon, lat) -> val o = p(lon, lat); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            if (close) close()
        }
        drawRect(Lake.NavyDeep)
        listOf(Geo.ontario, Geo.erie, Geo.stClair, Geo.huron, Geo.michigan).forEach { drawPath(poly(it, true), water) }
        drawPath(poly(Geo.stLawrence, false), water, style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // The whole road, dashed, then the part already run on top.
        val stops = Route.stops
        val all = Path().apply { stops.forEachIndexed { i, s -> val o = p(s.lon, s.lat); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
        drawPath(all, Lake.Faint, style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))))
        val km = mapKm.coerceIn(0.0, Route.TOTAL)
        val (rLat, rLon) = Route.pointAt(km)
        val done = Path().apply {
            val first = p(stops[0].lon, stops[0].lat); moveTo(first.x, first.y)
            stops.drop(1).filter { it.km <= km }.forEach { val o = p(it.lon, it.lat); lineTo(o.x, o.y) }
            val r = p(rLon, rLat); lineTo(r.x, r.y)
        }
        if (km > 0) drawPath(done, Lake.Red, style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Stops
        stops.forEach { s ->
            val o = p(s.lon, s.lat)
            val reached = s.km <= km + 0.01
            val r = if (s.major) 6f else 3.5f
            drawCircle(if (reached) Lake.Red else Lake.Surface3, r, o)
            drawCircle(if (reached) Color.White else Lake.Faint, r, o, style = Stroke(1.5f))
        }
        // Labels for the big stops
        stops.filter { it.major }.forEach { s ->
            val o = p(s.lon, s.lat)
            val goal = s == stops.last()
            val text = if (goal) "GRANT PARK" else s.name.uppercase()
            val layout = measurer.measure(text, if (goal) goalStyle else labelStyle)
            val below = s.name in setOf("Kingston", "Detroit", "Grant Park")
            var x = o.x - layout.size.width / 2f
            x = x.coerceIn(2f, size.width - layout.size.width - 2f)
            val y = if (below) o.y + 8f else o.y - layout.size.height - 8f
            drawText(layout, topLeft = Offset(x, y))
        }
        // Chicago star at Grant Park
        star(p(stops.last().lon, stops.last().lat), 11f, Lake.Red)
        // The runner
        runner(p(rLon, rLat))
    }
}

private fun DrawScope.star(c: Offset, r: Float, color: Color) {
    val path = Path()
    for (i in 0 until 12) {
        val a = Math.PI / 6 * i - Math.PI / 2
        val rr = if (i % 2 == 0) r else r * 0.5f
        val x = c.x + (rr * cos(a)).toFloat()
        val y = c.y + (rr * kotlin.math.sin(a)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
    drawPath(path, Color.White, style = Stroke(1.2f))
}

/** A little pixel runner standing on [at]. */
private fun DrawScope.runner(at: Offset) {
    val u = 2.6f
    val px = listOf(
        "..hh..",
        "..hh..",
        ".rrrr.",
        "r.rr.a",
        "..rr..",
        ".l..l.",
        "l....l",
    )
    val w = px[0].length * u
    val h = px.size * u
    val left = at.x - w / 2
    val top = at.y - h - 4f
    drawCircle(Color.Black.copy(alpha = 0.35f), 4f, Offset(at.x, at.y))
    px.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            val col = when (c) {
                'h' -> Color(0xFFF2C9A0)
                'r' -> Lake.Red
                'a' -> Color(0xFFF2C9A0)
                'l' -> Color(0xFF1B2B3B)
                else -> null
            }
            if (col != null) {
                drawRect(Color.White, Offset(left + x * u - 0.8f, top + y * u - 0.8f), Size(u + 1.6f, u + 1.6f))
            }
        }
    }
    px.forEachIndexed { y, row ->
        row.forEachIndexed { x, c ->
            val col = when (c) {
                'h' -> Color(0xFFF2C9A0)
                'r' -> Lake.Red
                'a' -> Color(0xFFF2C9A0)
                'l' -> Color(0xFF1B2B3B)
                else -> null
            }
            if (col != null) drawRect(col, Offset(left + x * u, top + y * u), Size(u, u))
        }
    }
}
