package com.illusion.messenger.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import com.illusion.messenger.theme.SeasonalMotion
import com.illusion.messenger.theme.SeasonalTheme
import kotlin.random.Random

/**
 * Лёгкая анимация частиц сезонной темы (снежинки/летучие мыши/лепестки/искры и т.п.) —
 * используется позади шапки приложения, позади списка сообщений в чате и позади нижнего меню,
 * чтобы у каждой сезонной темы была своя «эксклюзивная» анимация в этих трёх зонах.
 */
@Composable
fun SeasonalParticles(theme: SeasonalTheme, modifier: Modifier = Modifier, count: Int = 10, alpha: Float = 0.85f) {
    BoxWithConstraints(modifier) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        repeat(count) { i ->
            key(theme.theme.id, i) {
                val seed = remember(theme.theme.id, i) { Random(theme.theme.id.hashCode() * 31 + i) }
                val xFrac = remember { seed.nextFloat() }
                val sizeSp = remember { 12 + seed.nextInt(10) }
                // Чуть побыстрее, чем раньше (было 5000–10000 мс на цикл).
                val durMs = remember { 3500 + seed.nextInt(3500) }
                val delayMs = remember { seed.nextInt(durMs) }
                val driftPx = remember { (seed.nextFloat() - 0.5f) * 70f }
                val char = remember { theme.particles[seed.nextInt(theme.particles.size)] }
                val infinite = rememberInfiniteTransition(label = "seasonal_particle")
                val progress by infinite.animateFloat(
                    initialValue = 0f, targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durMs, delayMillis = delayMs, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ), label = "p"
                )
                val tx: Float
                val ty: Float
                when (theme.motion) {
                    SeasonalMotion.FALL -> {
                        tx = xFrac * widthPx + driftPx * progress
                        ty = progress * (heightPx + 60f) - 30f
                    }
                    SeasonalMotion.RISE -> {
                        tx = xFrac * widthPx + driftPx * progress
                        ty = heightPx - progress * (heightPx + 60f) + 30f
                    }
                    SeasonalMotion.FLY -> {
                        tx = progress * (widthPx + 100f) - 50f
                        ty = xFrac * heightPx
                    }
                }
                val rot = if (theme.rotate) progress * 360f else 0f
                Text(
                    text = char,
                    fontSize = sizeSp.sp,
                    modifier = Modifier.graphicsLayer {
                        translationX = tx; translationY = ty
                        rotationZ = rot
                        this.alpha = alpha
                    }
                )
            }
        }
    }
}
