package com.liftlog.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.Muscle
import com.liftlog.app.ui.theme.C
import kotlin.math.hypot
import kotlin.math.min

private const val BOX_W = 200f
private const val BOX_H = 440f
private const val FIBRE_GAP = 3.2f

private val BodyTop = Color(0xFF565C66)
private val BodyBottom = Color(0xFF3D4249)
private val IdleMuscle = Color(0xFF6E747E)
private val Seam = Color(0xFF32363C)
private val Fibre = Color(0x29000000)
private val HotLow = Color(0xFF8E1F26)
private val Shade = listOf(Color(0x29FFFFFF), Color(0x00FFFFFF), Color(0x38000000))

/** Parsed once: every muscle twice (right half and its mirror image). */
private object AnatomyShapes {
    class Shape(val muscle: Muscle, val path: Path, val bounds: Rect, val angle: Float)

    private val mirror = Matrix().apply { translate(BOX_W, 0f); scale(-1f, 1f) }

    private fun parse(d: String) = PathParser().parsePathString(d).toPath()
    private fun mirrored(p: Path) = Path().apply { addPath(p); transform(mirror) }

    private fun build(list: List<AnatomyPaths.P>): List<Shape> = list.flatMap { p ->
        val right = parse(p.d)
        val left = mirrored(right)
        listOf(Shape(p.muscle, right, right.getBounds(), p.fibreAngle), Shape(p.muscle, left, left.getBounds(), 180f - p.fibreAngle))
    }

    val body: Path by lazy {
        val half = parse(AnatomyPaths.silhouette)
        Path().apply { op(half, mirrored(half), PathOperation.Union) }
    }
    val front by lazy { build(AnatomyPaths.front) }
    val back by lazy { build(AnatomyPaths.back) }
}

fun heatColor(v: Float): Color = if (v <= 0f) IdleMuscle else lerp(HotLow, C.Accent, v.coerceIn(0f, 1f))

private fun DrawScope.muscle(s: AnatomyShapes.Shape, v: Float) {
    drawPath(s.path, heatColor(v))
    // fibre hatching, clipped to the muscle and rotated to its fibre direction
    clipPath(s.path) {
        val c = s.bounds.center
        val r = hypot(s.bounds.width, s.bounds.height) / 2 + 2f
        rotate(s.angle, pivot = c) {
            var y = -r
            while (y <= r) {
                drawLine(Fibre, Offset(c.x - r, c.y + y), Offset(c.x + r, c.y + y), strokeWidth = 0.6f)
                y += FIBRE_GAP
            }
        }
    }
    // soft light from the top-left, shadow to the bottom-right
    drawPath(s.path, Brush.linearGradient(Shade, start = s.bounds.topLeft, end = s.bounds.bottomRight))
    drawPath(s.path, Seam, style = Stroke(width = 1.1f, join = StrokeJoin.Round))
}

/** Rendered figures, so a body map is drawn once and then reused while lists scroll. */
private object FigureCache {
    private val map = object : LinkedHashMap<String, ImageBitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 24
    }
    @Synchronized fun get(key: String, make: () -> ImageBitmap): ImageBitmap = map.getOrPut(key, make)
}

private fun DrawScope.drawFigure(shapes: List<AnatomyShapes.Shape>, intensity: Map<Muscle, Float>) {
    val s = min(size.width / BOX_W, size.height / BOX_H)
    val left = (size.width - BOX_W * s) / 2
    val top = (size.height - BOX_H * s) / 2
    withTransform({ translate(left, top); scale(s, s, pivot = Offset.Zero) }) {
        drawPath(AnatomyShapes.body, Brush.verticalGradient(listOf(BodyTop, BodyBottom), startY = 0f, endY = BOX_H))
        for (m in shapes) muscle(m, intensity[m.muscle] ?: 0f)
    }
}

@Composable
private fun Figure(shapes: List<AnatomyShapes.Shape>, intensity: Map<Muscle, Float>, modifier: Modifier) {
    val side = if (shapes === AnatomyShapes.front) "f" else "b"
    val levels = intensity.entries.filter { it.value > 0f }.sortedBy { it.key.ordinal }
        .joinToString(",") { "${it.key.ordinal}:${(it.value * 100).toInt()}" }
    Canvas(modifier) {
        val w = size.width.toInt().coerceAtLeast(1); val h = size.height.toInt().coerceAtLeast(1)
        val img = FigureCache.get("$side|${w}x$h|$levels") {
            val bmp = ImageBitmap(w, h)
            CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
                drawFigure(shapes, intensity)
            }
            bmp
        }
        drawImage(img)
    }
}

/** Front and back anatomical figure; each muscle is shaded by its intensity (0..1). */
@Composable
fun BodyHeatmap(intensity: Map<Muscle, Float>, modifier: Modifier = Modifier, figureWidth: Int = 140, showLabels: Boolean = true) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("Front" to AnatomyShapes.front, "Back" to AnatomyShapes.back).forEach { (label, shapes) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Figure(shapes, intensity, Modifier.width(figureWidth.dp).height((figureWidth * BOX_H / BOX_W).dp))
                if (showLabels) {
                    Spacer(Modifier.height(4.dp))
                    Text(label, color = C.Text2, fontSize = 12.sp)
                }
            }
        }
    }
}

/** Primary / secondary legend for an exercise's muscle map. */
@Composable
fun MuscleLegend(primary: List<Muscle>, secondary: List<Muscle>) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LegendRow(heatColor(1f), "Primary", primary.joinToString { it.label })
        if (secondary.isNotEmpty()) LegendRow(heatColor(0.45f), "Secondary", secondary.joinToString { it.label })
    }
}

@Composable
private fun LegendRow(color: Color, title: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(title, color = C.Text2, fontSize = 13.sp, modifier = Modifier.width(80.dp))
        Text(value, fontSize = 14.sp)
    }
}
