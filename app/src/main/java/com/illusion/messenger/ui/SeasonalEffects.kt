package com.illusion.messenger.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.theme.SeasonalMotion
import com.illusion.messenger.theme.SeasonalTheme
import kotlin.random.Random

/**
 * Тёмный "праздничный" оверлей-градиент: мягко затемняет верх и низ экрана тематическим
 * тёмным оттенком (на основе цвета фона чата этой темы), оставляя центр почти прозрачным —
 * создаёт ощущение праздничной ночи/атмосферности, на фоне которого частицы ниже
 * (снег, звёзды и т.п.) смотрятся контрастнее и эффектнее. Рисуется под частицами.
 */
@Composable
fun SeasonalDim(theme: SeasonalTheme, modifier: Modifier = Modifier) {
    val base = Color(theme.theme.chatBg)
    val dark = Color(red = base.red * 0.3f, green = base.green * 0.3f, blue = base.blue * 0.3f, alpha = 1f)
    Box(
        modifier.background(
            Brush.verticalGradient(
                0f to dark.copy(alpha = 0.40f),
                0.22f to Color.Transparent,
                0.78f to Color.Transparent,
                1f to dark.copy(alpha = 0.48f)
            )
        )
    )
}

/**
 * Лёгкая анимация частиц сезонной темы (снежинки/летучие мыши/лепестки/искры и т.п.) —
 * используется поверх шапки приложения, поверх списка сообщений в чате и поверх нижнего меню,
 * чтобы у каждой сезонной темы была своя «эксклюзивная» анимация в этих трёх зонах.
 * Каждая частица теперь мерцает (меняет яркость) и имеет мягкое размытое "гало" позади —
 * это создаёт более красивый, праздничный bokeh-эффект, а не просто плоские символы.
 */
@Composable
fun SeasonalParticles(theme: SeasonalTheme, modifier: Modifier = Modifier, count: Int = 10, alpha: Float = 0.85f) {
    if (theme.particles.isEmpty()) return
    BoxWithConstraints(modifier) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        repeat(count) { i ->
            key(theme.theme.id, i) {
                val seed = remember(theme.theme.id, i) { Random(theme.theme.id.hashCode() * 31 + i) }
                val xFrac = remember { seed.nextFloat() }
                // Шире диапазон размеров — часть частиц крупнее, часть мельче, как в настоящем снегопаде.
                val sizeSp = remember { 11 + seed.nextInt(15) }
                // Чуть побыстрее, чем раньше (было 5000-10000 мс на цикл).
                val durMs = remember { 3500 + seed.nextInt(3500) }
                val delayMs = remember { seed.nextInt(durMs) }
                val driftPx = remember { (seed.nextFloat() - 0.5f) * 70f }
                val char = remember { theme.particles[seed.nextInt(theme.particles.size)] }
                val twinkleDur = remember { 900 + seed.nextInt(900) }
                val infinite = rememberInfiniteTransition(label = "seasonal_particle")
                val progress by infinite.animateFloat(
                    initialValue = 0f, targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durMs, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                        initialStartOffset = StartOffset(delayMs, StartOffsetType.FastForward)
                    ), label = "p"
                )
                // Мягкое мерцание яркости — добавляет праздничного "сияющего" эффекта,
                // особенно заметно на звёздах/искрах, но красиво смотрится на любых частицах.
                val twinkle by infinite.animateFloat(
                    initialValue = 0.55f, targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(twinkleDur, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ), label = "twinkle"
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
                val finalAlpha = (alpha * twinkle).coerceIn(0f, 1f)
                // Мягкое светящееся гало позади самой частицы — размытая увеличенная копия
                // того же символа (bokeh-эффект). На Android ниже API 31 blur() просто не
                // применяется (без падения/ошибки) — частица остаётся обычной, без гало.
                Text(
                    text = char,
                    fontSize = (sizeSp * 1.9f).sp,
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = tx; translationY = ty
                            rotationZ = rot
                            this.alpha = finalAlpha * 0.32f
                        }
                        .blur((sizeSp / 2).dp)
                )
                Text(
                    text = char,
                    fontSize = sizeSp.sp,
                    modifier = Modifier.graphicsLayer {
                        translationX = tx; translationY = ty
                        rotationZ = rot
                        this.alpha = finalAlpha
                    }
                )
            }
        }
    }
}
