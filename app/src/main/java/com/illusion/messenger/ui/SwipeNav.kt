package com.illusion.messenger.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Жесты как в Telegram:
 *  • свайп вправо с любого места экрана — «Назад» (экран уезжает, под ним виден предыдущий);
 *  • на вкладках нижней панели — свайп влево/вправо переключает вкладку.
 * Если жест начался на ползунке, холсте рисования или горизонтальном списке — они забирают его себе.
 */
@Composable
fun SwipeNavHost(nav: Nav, screen: @Composable (Screen) -> Unit) {
    val t = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val top = nav.top
    val prev = nav.stack.getOrNull(nav.stack.lastIndex - 1)
    val canBack = prev != null
    val tab = if (nav.onTabRoot) Tab.of(top) else null
    // Два чата подряд под пальцем не рисуем: чат при показе помечает себя «открытым»
    val showPrev = prev != null && !(prev is Screen.Chat && top is Screen.Chat)

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(canBack, tab, top) {
                if (!canBack && tab == null) return@pointerInput
                val vt = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    vt.resetTracking()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var total = 0f
                    val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        if (canBack && over < 0f) return@awaitHorizontalTouchSlopOrCancellation   // назад — только вправо
                        change.consume()
                        total = over
                    } ?: return@awaitEachGesture

                    // UNDISPATCHED: сдвиг применяется сразу, а не «догоняет» потом и не сбивает анимацию отпускания
                    fun show() {
                        val v = if (canBack) total.coerceAtLeast(0f) else total * 0.35f
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { dx.snapTo(v) }
                    }
                    show()
                    horizontalDrag(start.id) { ch ->
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        total += ch.positionChange().x
                        ch.consume()
                        show()
                    }

                    val w = width.toFloat()
                    val v = vt.calculateVelocity().x
                    if (canBack) {
                        val go = total > w * 0.33f || (v > 1100f && total > w * 0.06f)
                        val from = top
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            if (go) {
                                dx.animateTo(w, tween(170))
                                // Системный жест «Назад» мог уже закрыть этот экран — второй раз не уходим
                                if (nav.top == from) nav.back()
                                dx.snapTo(0f)
                            } else dx.animateTo(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
                        }
                    } else if (tab != null) {
                        val i = tab.ordinal
                        val next = when {
                            (total < -w * 0.25f || v < -900f) && i < Tab.entries.lastIndex -> i + 1
                            (total > w * 0.25f || v > 900f) && i > 0 -> i - 1
                            else -> null
                        }
                        scope.launch(start = CoroutineStart.UNDISPATCHED) {
                            if (next != null) {
                                nav.tab(Tab.entries[next].screen)
                                // новая вкладка «въезжает» с той стороны, куда вели палец
                                dx.snapTo(if (next > i) w * 0.18f else -w * 0.18f)
                                dx.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                            } else dx.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                        }
                    }
                }
            }
    ) {
        // Слот предыдущего экрана существует всегда, чтобы текущий экран не пересоздавался при начале свайпа
        Box(Modifier.fillMaxSize()) {
            val progress = (dx.value / width).coerceIn(0f, 1f)
            if (canBack && showPrev && dx.value > 0f && prev != null) {
                Box(Modifier.fillMaxSize()
                    .graphicsLayer { translationX = -width * 0.28f * (1f - progress) }
                    .background(Color(t.background))) {
                    // Если возвращаемся на вкладку — у неё будет нижняя панель, отступы такие же, как после возврата
                    val inset = if (nav.stack.size == 2 && Tab.of(prev) != null) (BOTTOM_BAR_HEIGHT + 40).dp else 0.dp
                    CompositionLocalProvider(LocalBottomInset provides inset) { key(prev) { screen(prev) } }
                }
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f * (1f - progress))))
            }
        }
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = dx.value }
                .then(if (canBack && dx.value > 0f) Modifier.shadow(18.dp) else Modifier)
                .background(Color(t.background))
        ) { key(top) { screen(top) } }
    }
}
