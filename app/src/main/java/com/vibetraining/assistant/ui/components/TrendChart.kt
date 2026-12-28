package com.vibetraining.assistant.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vibetraining.assistant.ui.theme.Lake
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

/** One value a day. */
data class TrendPoint(val date: LocalDate, val value: Double)

/** A single line over time. Tap it to read a point; the last one is shown until then. */
@Composable
fun TrendLine(points: List<TrendPoint>, format: (Double) -> String, label: String, modifier: Modifier = Modifier) {
    if (points.isEmpty()) return
    var picked by remember(points) { mutableStateOf(points.lastIndex) }
    val lo = points.minOf { it.value }
    val hi = points.maxOf { it.value }
    val from = points.first().date.toEpochDay()
    val span = (points.last().date.toEpochDay() - from).coerceAtLeast(1).toFloat()
    val p = points[picked.coerceIn(points.indices)]
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "$label · ${p.date.format(DAY)}: ${format(p.value)}",
            style = MaterialTheme.typography.bodySmall, color = Lake.Muted,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The top and bottom lines are the highest and lowest value, so the labels read true.
            Column(Modifier.height(120.dp), verticalArrangement = if (hi > lo) Arrangement.SpaceBetween else Arrangement.Center) {
                Text(format(hi), style = MaterialTheme.typography.labelSmall, color = Lake.Faint)
                if (hi > lo) Text(format(lo), style = MaterialTheme.typography.labelSmall, color = Lake.Faint)
            }
            Spacer(Modifier.width(8.dp))
            Canvas(
                Modifier.weight(1f).height(120.dp).padding(horizontal = 8.dp, vertical = 6.dp)
                    .semantics { contentDescription = "$label, from ${format(points.first().value)} to ${format(points.last().value)}" }
                    .pointerInput(points) {
                        detectTapGestures { o ->
                            picked = points.indices.minBy { abs((points[it].date.toEpochDay() - from) / span * size.width - o.x) }
                        }
                    }
            ) {
                fun at(t: TrendPoint) = Offset(
                    if (points.size == 1) size.width / 2 else (t.date.toEpochDay() - from) / span * size.width,
                    if (hi > lo) ((hi - t.value) / (hi - lo)).toFloat() * size.height else size.height / 2,
                )
                listOf(0f, 0.5f, 1f).forEach { f ->
                    drawLine(Lake.Border, Offset(0f, f * size.height), Offset(size.width, f * size.height), strokeWidth = 1f)
                }
                val sel = at(p)
                drawLine(Lake.BorderStrong, Offset(sel.x, 0f), Offset(sel.x, size.height), strokeWidth = 1.dp.toPx())
                val path = Path()
                points.forEachIndexed { i, t -> at(t).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                drawPath(path, Lake.Blue, style = Stroke(width = 2.dp.toPx()))
                points.forEach { drawCircle(Lake.Blue, radius = 3.dp.toPx(), center = at(it)) }
                drawCircle(Lake.Surface, radius = 7.dp.toPx(), center = sel)
                drawCircle(Lake.Blue, radius = 5.dp.toPx(), center = sel)
            }
        }
        if (points.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(points.first().date.format(DAY), style = MaterialTheme.typography.labelSmall, color = Lake.Faint)
            Text(points.last().date.format(DAY), style = MaterialTheme.typography.labelSmall, color = Lake.Faint)
        }
    }
}

/**
 * One row of 0 to 10 bars, a bar per session, with a dashed line at [okUpTo]. A 0 is a flat tick, so
 * a session without pain still shows. [picked] is shared by the rows above and below.
 */
@Composable
fun ScoreBars(
    label: String,
    values: List<Int>,
    okUpTo: Int,
    picked: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val v = values[picked.coerceIn(values.indices)]
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(48.dp))
        Canvas(
            Modifier.weight(1f).height(44.dp)
                .semantics { contentDescription = "$label pain by session: ${values.joinToString(", ")}" }
                .pointerInput(values) {
                    detectTapGestures { o -> onPick((o.x / (size.width / values.size.toFloat())).toInt().coerceIn(values.indices)) }
                }
        ) {
            val slot = size.width / values.size
            val w = minOf(slot - 2.dp.toPx(), 14.dp.toPx()).coerceAtLeast(2f)
            fun y(n: Int) = size.height * (1 - n / 10f)
            drawLine(Lake.Border, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1f)
            drawLine(
                Lake.BorderStrong, Offset(0f, y(okUpTo)), Offset(size.width, y(okUpTo)), strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
            values.forEachIndexed { i, n ->
                val x = i * slot + (slot - w) / 2
                val color = if (i == picked) Lake.BlueSoft else Lake.Blue
                if (n == 0) drawRect(color, Offset(x, size.height - 2.dp.toPx()), Size(w, 2.dp.toPx()))
                else {
                    val r = CornerRadius(minOf(4.dp.toPx(), w / 2))
                    drawPath(
                        Path().apply { addRoundRect(RoundRect(Rect(Offset(x, y(n)), Size(w, size.height - y(n))), topLeft = r, topRight = r)) },
                        color,
                    )
                }
            }
        }
        Text("$v", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End, modifier = Modifier.width(32.dp))
    }
}
