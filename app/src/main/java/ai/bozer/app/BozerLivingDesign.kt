package ai.bozer.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * BOZER's living visual language: an atmospheric field and a fluid optical core.
 * Motion is deliberately slow and low-contrast so it feels alive without
 * competing with text, draining attention, or turning every frame into noise.
 */
@androidx.compose.runtime.Composable
internal fun BozerLivingBackdrop(modifier: Modifier = Modifier) {
    val motion = rememberInfiniteTransition(label = "bozer-atmosphere")
    val drift = motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 24000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "atmosphere-drift"
    ).value
    val shimmer = motion.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "atmosphere-shimmer"
    ).value

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Color(0xFFF4F7F4))

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFDAF0EA).copy(alpha = 0.64f), Color.Transparent),
                center = Offset(w * (0.14f + drift * 0.12f), h * 0.16f),
                radius = w * 0.82f
            ),
            radius = w * 0.82f,
            center = Offset(w * (0.14f + drift * 0.12f), h * 0.16f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFE8E2F7).copy(alpha = 0.46f), Color.Transparent),
                center = Offset(w * (0.92f - drift * 0.12f), h * 0.70f),
                radius = w * 0.72f
            ),
            radius = w * 0.72f,
            center = Offset(w * (0.92f - drift * 0.12f), h * 0.70f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFEAD6).copy(alpha = shimmer * 0.48f), Color.Transparent),
                center = Offset(w * 0.58f, h * (0.34f + drift * 0.08f)),
                radius = w * 0.55f
            ),
            radius = w * 0.55f,
            center = Offset(w * 0.58f, h * (0.34f + drift * 0.08f))
        )

        val upperWave = Path().apply {
            moveTo(-w * 0.08f, h * (0.26f + drift * 0.035f))
            cubicTo(w * 0.20f, h * 0.08f, w * 0.57f, h * 0.43f, w * 1.08f, h * 0.18f)
        }
        drawPath(
            path = upperWave,
            brush = Brush.linearGradient(
                listOf(Color(0xFF8DCFC0).copy(alpha = 0.17f), Color(0xFFAFA0D8).copy(alpha = 0.10f), Color.Transparent)
            ),
            style = Stroke(width = w * 0.012f, cap = StrokeCap.Round)
        )

        val lowerWave = Path().apply {
            moveTo(-w * 0.04f, h * (0.82f - drift * 0.025f))
            cubicTo(w * 0.29f, h * 0.57f, w * 0.71f, h * 1.02f, w * 1.08f, h * 0.73f)
        }
        drawPath(
            path = lowerWave,
            brush = Brush.linearGradient(
                listOf(Color.Transparent, Color(0xFF9CCBC5).copy(alpha = 0.14f), Color(0xFFB5A5D8).copy(alpha = 0.12f))
            ),
            style = Stroke(width = w * 0.008f, cap = StrokeCap.Round)
        )

        val particles = listOf(
            Offset(0.12f, 0.39f), Offset(0.83f, 0.28f), Offset(0.72f, 0.57f),
            Offset(0.21f, 0.69f), Offset(0.92f, 0.88f), Offset(0.43f, 0.16f)
        )
        particles.forEachIndexed { index, point ->
            val twinkle = 0.28f + 0.24f * (0.5f + 0.5f * sin((drift * 2f * PI + index).toFloat()))
            drawCircle(
                color = Color(0xFF6FA99F).copy(alpha = twinkle * 0.44f),
                radius = if (index % 2 == 0) w * 0.0032f else w * 0.0022f,
                center = Offset(w * point.x, h * point.y)
            )
        }
    }
}

/** A single signature shape used as BOZER's visual heartbeat throughout the app. */
@androidx.compose.runtime.Composable
internal fun BozerLivingOrb(size: Dp, active: Boolean, modifier: Modifier = Modifier) {
    val motion = rememberInfiniteTransition(label = "bozer-living-core")
    val rotation = motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 7800 else 15000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "core-rotation"
    ).value
    val breath = motion.animateFloat(
        initialValue = 0.965f,
        targetValue = if (active) 1.045f else 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (active) 2100 else 3900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core-breath"
    ).value
    val glow = if (active) 0.92f else 0.60f

    Canvas(modifier.size(size)) {
        val side = this.size.minDimension
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val outer = side * 0.48f
        val core = side * 0.335f * breath

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFBDE6D9).copy(alpha = 0.32f * glow),
                    Color(0xFFD8CFF0).copy(alpha = 0.18f * glow),
                    Color.Transparent
                ),
                center = center,
                radius = side * 0.52f
            ),
            radius = side * 0.52f,
            center = center
        )

        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFFEF9), Color(0xFFE1F2EB), Color(0xFFE4DEF5), Color(0xFFFFEBD8)),
                start = Offset(side * 0.20f, side * 0.10f),
                end = Offset(side * 0.80f, side * 0.90f)
            ),
            radius = core,
            center = center
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.95f), Color(0xFFE8F5F0).copy(alpha = 0.12f), Color.Transparent),
                center = Offset(center.x - core * 0.30f, center.y - core * 0.40f),
                radius = core * 1.14f
            ),
            radius = core,
            center = center
        )

        drawCircle(
            color = Color(0xFF8ABDB1).copy(alpha = 0.40f),
            radius = outer,
            center = center,
            style = Stroke(width = side * 0.007f)
        )
        drawArc(
            brush = Brush.sweepGradient(
                listOf(Color.Transparent, Color(0xFF69BBA9).copy(alpha = 0.90f), Color(0xFFB7A6DE).copy(alpha = 0.88f), Color.Transparent)
            ),
            startAngle = rotation,
            sweepAngle = 218f,
            useCenter = false,
            topLeft = Offset(center.x - outer, center.y - outer),
            size = Size(outer * 2f, outer * 2f),
            style = Stroke(width = side * 0.027f, cap = StrokeCap.Round)
        )
        drawArc(
            color = Color.White.copy(alpha = 0.88f),
            startAngle = 190f - rotation * 0.62f,
            sweepAngle = 92f,
            useCenter = false,
            topLeft = Offset(center.x - outer * 0.83f, center.y - outer * 0.83f),
            size = Size(outer * 1.66f, outer * 1.66f),
            style = Stroke(width = side * 0.012f, cap = StrokeCap.Round)
        )

        val orbitAngle = rotation * (PI / 180f)
        val orbitPoint = Offset(
            center.x + cos(orbitAngle) * outer * 0.95f,
            center.y + sin(orbitAngle) * outer * 0.95f
        )
        drawCircle(Color.White.copy(alpha = 0.96f), radius = side * 0.026f, center = orbitPoint)
        drawCircle(Color(0xFF65AFA0).copy(alpha = 0.52f), radius = side * 0.010f, center = orbitPoint)

        val innerRibbon = Path().apply {
            moveTo(center.x - core * 0.70f, center.y + core * 0.20f)
            cubicTo(
                center.x - core * 0.12f, center.y - core * 0.76f,
                center.x + core * 0.78f, center.y - core * 0.36f,
                center.x + core * 0.42f, center.y + core * 0.48f
            )
        }
        drawPath(
            path = innerRibbon,
            color = Color.White.copy(alpha = 0.46f),
            style = Stroke(width = side * 0.012f, cap = StrokeCap.Round)
        )
    }
}
