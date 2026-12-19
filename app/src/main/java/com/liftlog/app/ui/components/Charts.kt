package com.liftlog.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.Muscle
import com.liftlog.app.ui.theme.C
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Bar chart with tap-to-select. Shows the selected (or last) bar's value above the chart. */
@Composable
fun BarChart(
    values: List<Double>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    valueText: (Double) -> String,
    captionFor: (Int) -> String = { labels.getOrElse(it) { "" } },
    color: Color = C.Accent,
    height: Int = 180,
) {
    var selected by remember(values.size) { mutableIntStateOf(values.lastIndex) }
    val tm = rememberTextMeasurer()
    val maxV = max(values.maxOrNull() ?: 0.0, 1e-9)
    Column(modifier) {
        if (values.isNotEmpty() && selected in values.indices) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(valueText(values[selected]), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(captionFor(selected), color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
        Canvas(
            Modifier.fillMaxWidth().height(height.dp).pointerInput(values) {
                detectTapGestures { o ->
                    if (values.isEmpty()) return@detectTapGestures
                    val slot = size.width / values.size.toFloat()
                    selected = (o.x / slot).toInt().coerceIn(0, values.lastIndex)
                }
            }
        ) {
            if (values.isEmpty()) return@Canvas
            val labelH = 18.dp.toPx()
            val chartH = size.height - labelH
            val slot = size.width / values.size
            val barW = (slot * 0.62f).coerceAtMost(28.dp.toPx())
            // grid
            for (i in 0..3) {
                val y = chartH * i / 3f
                drawLine(C.Surface2, Offset(0f, y), Offset(size.width, y), 1f)
            }
            val labelEvery = when { values.size > 30 -> 8; values.size > 10 -> 4; values.size > 6 -> 2; else -> 1 }
            values.forEachIndexed { i, v ->
                val h = (v / maxV * (chartH - 4.dp.toPx())).toFloat()
                val x = slot * i + (slot - barW) / 2
                val c = if (i == selected) color else color.copy(alpha = 0.45f)
                if (v > 0) drawRoundRect(c, Offset(x, chartH - h), Size(barW, h), CornerRadius(4.dp.toPx()))
                if ((values.lastIndex - i) % labelEvery == 0 && i < labels.size) {
                    val layout = tm.measure(labels[i], TextStyle(color = C.Text2, fontSize = 10.sp))
                    drawText(layout, topLeft = Offset((slot * i + slot / 2 - layout.size.width / 2).coerceIn(0f, size.width - layout.size.width), chartH + 4.dp.toPx()))
                }
            }
        }
    }
}

/** Line chart over time. Tap to select a point. */
@Composable
fun LineChart(
    points: List<Pair<Long, Double>>,
    modifier: Modifier = Modifier,
    valueText: (Double) -> String,
    dateText: (Long) -> String,
    color: Color = C.Accent,
    height: Int = 200,
) {
    var selected by remember(points.size) { mutableIntStateOf(points.lastIndex) }
    val tm = rememberTextMeasurer()
    Column(modifier) {
        if (points.isNotEmpty() && selected in points.indices) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(valueText(points[selected].second), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(dateText(points[selected].first), color = C.Text2, fontSize = 13.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
        Canvas(
            Modifier.fillMaxWidth().height(height.dp).pointerInput(points) {
                detectTapGestures { o ->
                    if (points.isEmpty()) return@detectTapGestures
                    val left = 40.dp.toPx()
                    val w = size.width - left
                    val idx = if (points.size == 1) 0 else ((o.x - left) / w * (points.size - 1)).toInt()
                    selected = idx.coerceIn(0, points.lastIndex)
                }
            }
        ) {
            if (points.isEmpty()) return@Canvas
            val left = 40.dp.toPx()
            val bottom = 4.dp.toPx()
            val minV = points.minOf { it.second }
            val maxV = points.maxOf { it.second }
            val pad = if (maxV == minV) max(1.0, maxV * 0.1) else (maxV - minV) * 0.12
            val lo = (minV - pad).coerceAtLeast(0.0)
            val hi = maxV + pad
            val chartW = size.width - left
            val chartH = size.height - bottom
            fun px(i: Int) = left + if (points.size == 1) chartW / 2 else chartW * i / (points.size - 1)
            fun py(v: Double) = (chartH - (v - lo) / (hi - lo) * chartH).toFloat()
            for (k in 0..3) {
                val v = lo + (hi - lo) * k / 3
                val y = py(v)
                drawLine(C.Surface2, Offset(left, y), Offset(size.width, y), 1f)
                val layout = tm.measure(valueText(v).take(7), TextStyle(color = C.Text3, fontSize = 9.sp))
                drawText(layout, topLeft = Offset(0f, (y - layout.size.height / 2).coerceIn(0f, size.height - layout.size.height)))
            }
            val path = Path()
            points.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(i), py(p.second)) else path.lineTo(px(i), py(p.second)) }
            val fill = Path().apply {
                addPath(path); lineTo(px(points.lastIndex), chartH); lineTo(px(0), chartH); close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
            drawPath(path, color, style = Stroke(width = 2.5.dp.toPx()))
            points.forEachIndexed { i, p ->
                val r = if (i == selected) 6.dp.toPx() else 3.dp.toPx()
                drawCircle(if (i == selected) Color.White else color, r, Offset(px(i), py(p.second)))
            }
            if (selected in points.indices) {
                val x = px(selected)
                drawLine(C.Text3, Offset(x, 0f), Offset(x, chartH), 1f)
            }
        }
    }
}

/** Radar chart comparing two distributions on the same axes. */
@Composable
fun RadarChart(labels: List<String>, current: List<Double>, previous: List<Double>, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    Canvas(modifier.fillMaxWidth().height(280.dp)) {
        val n = labels.size
        if (n < 3) return@Canvas
        val cx = size.width / 2
        val cy = size.height / 2
        val r = size.minDimension / 2 - 34.dp.toPx()
        val maxV = max(max(current.maxOrNull() ?: 0.0, previous.maxOrNull() ?: 0.0), 1e-9)
        fun pt(i: Int, frac: Double): Offset {
            val a = -PI / 2 + 2 * PI * i / n
            return Offset((cx + cos(a) * r * frac).toFloat(), (cy + sin(a) * r * frac).toFloat())
        }
        for (ring in 1..4) {
            val p = Path()
            for (i in 0 until n) { val o = pt(i, ring / 4.0); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            p.close(); drawPath(p, C.Surface3, style = Stroke(1f))
        }
        for (i in 0 until n) {
            drawLine(C.Surface3, Offset(cx, cy), pt(i, 1.0), 1f)
            val layout = tm.measure(labels[i], TextStyle(color = C.Text2, fontSize = 11.sp))
            val o = pt(i, 1.18)
            drawText(layout, topLeft = Offset(o.x - layout.size.width / 2, o.y - layout.size.height / 2))
        }
        fun poly(vals: List<Double>, color: Color) {
            val p = Path()
            vals.forEachIndexed { i, v -> val o = pt(i, v / maxV); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            p.close()
            drawPath(p, color.copy(alpha = 0.25f))
            drawPath(p, color, style = Stroke(2.dp.toPx()))
        }
        poly(previous, C.Text3)
        poly(current, C.Accent)
    }
}

private data class Region(val muscle: Muscle?, val l: Float, val t: Float, val r: Float, val b: Float)

private val front = listOf(
    Region(null, 41f, 2f, 59f, 22f),
    Region(Muscle.NECK, 45f, 21f, 55f, 28f),
    Region(Muscle.TRAPS, 36f, 26f, 64f, 31f),
    Region(Muscle.SHOULDERS, 21f, 30f, 35f, 46f), Region(Muscle.SHOULDERS, 65f, 30f, 79f, 46f),
    Region(Muscle.CHEST, 36f, 32f, 49.5f, 50f), Region(Muscle.CHEST, 50.5f, 32f, 64f, 50f),
    Region(Muscle.BICEPS, 18f, 47f, 30f, 70f), Region(Muscle.BICEPS, 70f, 47f, 82f, 70f),
    Region(Muscle.FOREARMS, 13f, 72f, 26f, 100f), Region(Muscle.FOREARMS, 74f, 72f, 87f, 100f),
    Region(Muscle.ABS, 42f, 52f, 58f, 92f),
    Region(Muscle.OBLIQUES, 35f, 52f, 41f, 90f), Region(Muscle.OBLIQUES, 59f, 52f, 65f, 90f),
    Region(Muscle.ABDUCTORS, 29f, 94f, 33.5f, 122f), Region(Muscle.ABDUCTORS, 66.5f, 94f, 71f, 122f),
    Region(Muscle.QUADS, 34f, 96f, 48f, 146f), Region(Muscle.QUADS, 52f, 96f, 66f, 146f),
    Region(Muscle.ADDUCTORS, 46f, 96f, 54f, 120f),
    Region(Muscle.CALVES, 35f, 154f, 47f, 192f), Region(Muscle.CALVES, 53f, 154f, 65f, 192f),
)

private val back = listOf(
    Region(null, 41f, 2f, 59f, 22f),
    Region(Muscle.NECK, 45f, 21f, 55f, 26f),
    Region(Muscle.TRAPS, 35f, 25f, 65f, 43f),
    Region(Muscle.SHOULDERS, 21f, 30f, 34f, 46f), Region(Muscle.SHOULDERS, 66f, 30f, 79f, 46f),
    Region(Muscle.UPPER_BACK, 36f, 44f, 64f, 56f),
    Region(Muscle.LATS, 34f, 56f, 49.5f, 80f), Region(Muscle.LATS, 50.5f, 56f, 66f, 80f),
    Region(Muscle.TRICEPS, 18f, 47f, 30f, 70f), Region(Muscle.TRICEPS, 70f, 47f, 82f, 70f),
    Region(Muscle.FOREARMS, 13f, 72f, 26f, 100f), Region(Muscle.FOREARMS, 74f, 72f, 87f, 100f),
    Region(Muscle.LOWER_BACK, 41f, 81f, 59f, 94f),
    Region(Muscle.GLUTES, 33f, 95f, 49.5f, 118f), Region(Muscle.GLUTES, 50.5f, 95f, 67f, 118f),
    Region(Muscle.HAMSTRINGS, 34f, 120f, 48.5f, 150f), Region(Muscle.HAMSTRINGS, 51.5f, 120f, 66f, 150f),
    Region(Muscle.CALVES, 35f, 154f, 47f, 192f), Region(Muscle.CALVES, 53f, 154f, 65f, 192f),
)

/** Front and back body figure; each muscle is tinted by its intensity (0..1). */
@Composable
fun BodyHeatmap(intensity: Map<Muscle, Float>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("Front" to front, "Back" to back).forEach { (label, regions) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.width(130.dp).height(260.dp)) {
                    val sx = size.width / 100f
                    val sy = size.height / 200f
                    for (rg in regions) {
                        val v = rg.muscle?.let { intensity[it] } ?: 0f
                        val col = if (rg.muscle == null) C.Surface3 else if (v <= 0f) C.Surface2 else lerp(Color(0xFF5A2A12), C.Accent, v.coerceIn(0f, 1f))
                        drawRoundRect(col, Offset(rg.l * sx, rg.t * sy), Size((rg.r - rg.l) * sx, (rg.b - rg.t) * sy), CornerRadius(5.dp.toPx()))
                    }
                }
                Text(label, color = C.Text2, fontSize = 12.sp)
            }
        }
    }
}
