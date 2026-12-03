package com.micro.gameportal

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight win celebration: ~40 palette-colored particles burst from the
 * centre and fall under gravity. Runs once per composition and honours the
 * system reduce-motion setting by drawing a single static frame.
 */
@Composable
fun Confetti(palette: Palette, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = Motion.durationMillis(GameThemeSpec.CONFETTI_DURATION_MS),
                easing = LinearEasing,
            ),
        )
    }
    val particles = remember {
        val random = Random(2048)
        List(GameThemeSpec.CONFETTI_PARTICLES) {
            Particle(
                angle = random.nextFloat() * 2f * PI.toFloat(),
                speed = 0.35f + random.nextFloat() * 0.65f,
                size = 3f + random.nextFloat() * 5f,
                spin = random.nextFloat() * 2f - 1f,
                accent = random.nextBoolean(),
            )
        }
    }
    val colors = remember(palette) {
        listOf(Color(palette.primary), Color(palette.accent))
    }
    Canvas(modifier = modifier) {
        val t = progress.value
        val origin = Offset(size.width / 2f, size.height * 0.38f)
        val spread = size.minDimension * 0.55f
        val gravity = size.height * 0.45f
        particles.forEach { p ->
            val distance = spread * p.speed * t
            val x = origin.x + cos(p.angle) * distance
            val y = origin.y + sin(p.angle) * distance * 0.6f + gravity * t * t
            val alpha = (1f - t * 0.85f).coerceIn(0f, 1f)
            drawCircle(
                color = colors[if (p.accent) 1 else 0].copy(alpha = alpha),
                radius = p.size,
                center = Offset(x, y),
            )
        }
    }
}

private data class Particle(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val spin: Float,
    val accent: Boolean,
)
