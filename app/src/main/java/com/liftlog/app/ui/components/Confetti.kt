package com.liftlog.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/* ---------------------------------------------------------------------- */
/* Confetti                                                                */
/* ---------------------------------------------------------------------- */

private val ConfettiColors = listOf(
    0xFFE8303A, 0xFFFF8A3D, 0xFFFFD23F, 0xFF2ECC71, 0xFF3DA5F4, 0xFF7C5CFF, 0xFF9FC3E6, 0xFFFF5FA2,
).map { Color(it) }

/** One confetti piece. Positions are fractions of the canvas; speeds are fractions per second. */
private class Piece(
    val x0: Float, val y0: Float, val vx: Float, val vy: Float, val drag: Float, val fall: Float,
    val wobble: Float, val wobbleHz: Float, val phase: Float, val spin: Float, val flipHz: Float,
    val sizeDp: Float, val shape: Int, val color: Color, val delay: Float, val life: Float,
)

private fun makePieces(n: Int, seed: Int): List<Piece> {
    val r = Random(seed)
    fun f(a: Float, b: Float) = a + r.nextFloat() * (b - a)
    return List(n) {
        Piece(
            x0 = f(0.38f, 0.62f), y0 = f(0.02f, 0.08f),
            vx = f(-1.0f, 1.0f).let { it * kotlin.math.abs(it) } * 2.1f + f(-0.15f, 0.15f),
            vy = f(-1.25f, 0.35f),
            drag = f(2.4f, 3.6f), fall = f(0.24f, 0.42f),
            wobble = f(0.006f, 0.022f), wobbleHz = f(1.5f, 3.2f), phase = f(0f, 6.283f),
            spin = f(-540f, 540f), flipHz = f(1.2f, 3.4f),
            sizeDp = f(5f, 10f), shape = r.nextInt(4), color = ConfettiColors[r.nextInt(ConfettiColors.size)],
            delay = f(0f, 0.12f), life = f(1.9f, 2.6f),
        )
    }
}

/**
 * A one-shot burst of confetti from the top centre: the pieces spray out, slow down,
 * then flutter and drift down while fading out. Draws nothing once it is over.
 */
@Composable
fun ConfettiBurst(modifier: Modifier = Modifier, startDelayMs: Long = 320, count: Int = 170, onDone: () -> Unit = {}) {
    val pieces = remember { makePieces(count, System.nanoTime().toInt()) }
    val t = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        delay(startDelayMs)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        t.animateTo(2.8f, tween(2800, easing = LinearEasing))
        onDone()
    }
    Canvas(modifier) {
        val time = t.value
        if (time <= 0f || time >= 2.8f) return@Canvas
        val w = size.width; val h = size.height
        val tri = Path()
        pieces.forEach { p ->
            val lt = time - p.delay
            if (lt <= 0f || lt >= p.life) return@forEach
            val ease = (1f - exp(-p.drag * lt)) / p.drag
            val vt = p.fall
            val x = (p.x0 + p.vx * ease + p.wobble * sin(p.wobbleHz * 6.283f * lt + p.phase) * (1f - exp(-2f * lt))) * w
            val y = (p.y0 + (p.vy - vt) * ease + vt * lt) * h
            val alpha = when {
                lt < 0.08f -> lt / 0.08f
                lt > p.life - 0.6f -> ((p.life - lt) / 0.6f).coerceIn(0f, 1f)
                else -> 1f
            }
            val s = p.sizeDp * density
            val flip = cos(p.flipHz * 6.283f * lt + p.phase)
            withTransform({
                translate(x, y)
                rotate(p.spin * lt + p.phase * 57f, Offset.Zero)
                scale(if (kotlin.math.abs(flip) < 0.15f) 0.15f else flip, 1f, Offset.Zero)
            }) {
                when (p.shape) {
                    0 -> drawRect(p.color, Offset(-s / 2, -s * 0.22f), Size(s, s * 0.44f), alpha = alpha)
                    1 -> {
                        tri.reset()
                        tri.moveTo(0f, -s * 0.5f); tri.lineTo(s * 0.45f, s * 0.4f); tri.lineTo(-s * 0.45f, s * 0.4f); tri.close()
                        drawPath(tri, p.color, alpha = alpha)
                    }
                    2 -> drawCircle(p.color, s * 0.36f, Offset.Zero, alpha = alpha)
                    else -> drawArc(p.color, 0f, 180f, true, Offset(-s / 2, -s / 2), Size(s, s), alpha = alpha)
                }
            }
        }
    }
}
