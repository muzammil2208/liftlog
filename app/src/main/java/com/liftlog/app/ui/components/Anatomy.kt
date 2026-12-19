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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.Muscle
import com.liftlog.app.ui.theme.C
import kotlin.math.min

private const val BOX_W = 200f
private const val BOX_H = 420f

private val BodyColor = Color(0xFF2A2A30)
private val IdleMuscle = Color(0xFF3A3A42)
private val Seam = Color(0xFF1B1B1F)
private val LowHeat = Color(0xFF5C161B)

/** Parsed once: every shape twice (right half + its mirror) unless it sits on the centre line. */
private object AnatomyShapes {
    class Shape(val muscle: Muscle?, val path: Path)

    private val mirror = Matrix().apply { translate(BOX_W, 0f); scale(-1f, 1f) }

    private fun build(list: List<AnatomyPaths.P>): List<Shape> = list.flatMap { p ->
        val path = PathParser().parsePathString(p.d).toPath()
        if (p.center) listOf(Shape(p.muscle, path))
        else listOf(Shape(p.muscle, path), Shape(p.muscle, Path().apply { addPath(path); transform(mirror) }))
    }

    val base by lazy { build(AnatomyPaths.frontBase) }
    val front by lazy { build(AnatomyPaths.front) }
    val back by lazy { build(AnatomyPaths.back) }
}

fun heatColor(v: Float): Color = if (v <= 0f) IdleMuscle else lerp(LowHeat, C.Accent, v.coerceIn(0f, 1f))

@Composable
private fun Figure(muscles: List<AnatomyShapes.Shape>, intensity: Map<Muscle, Float>, modifier: Modifier) {
    Canvas(modifier) {
        val s = min(size.width / BOX_W, size.height / BOX_H)
        val left = (size.width - BOX_W * s) / 2
        val top = (size.height - BOX_H * s) / 2
        withTransform({ translate(left, top); scale(s, s, pivot = Offset.Zero) }) {
            for (b in AnatomyShapes.base) drawPath(b.path, BodyColor)
            for (m in muscles) {
                drawPath(m.path, heatColor(m.muscle?.let { intensity[it] } ?: 0f))
                drawPath(m.path, Seam, style = Stroke(width = 1.3f, join = StrokeJoin.Round))
            }
        }
    }
}

/** Front and back anatomical figure; each muscle is shaded by its intensity (0..1). */
@Composable
fun BodyHeatmap(intensity: Map<Muscle, Float>, modifier: Modifier = Modifier, figureWidth: Int = 140) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("Front" to AnatomyShapes.front, "Back" to AnatomyShapes.back).forEach { (label, shapes) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Figure(shapes, intensity, Modifier.width(figureWidth.dp).height((figureWidth * BOX_H / BOX_W).dp))
                Spacer(Modifier.height(4.dp))
                Text(label, color = C.Text2, fontSize = 12.sp)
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
