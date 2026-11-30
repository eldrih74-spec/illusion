package com.illusion.messenger.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.ui.icons.Ic
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.theme.accentGradientEnd

import kotlin.math.sin
import kotlin.math.PI

/*
 * «Жидкое стекло» как в Telegram 2026: полупрозрачные панели, под которыми размыто то, что лежит ниже.
 *  • glassSource — помечает содержимое экрана; оно записывается в слой (GraphicsLayer) при каждой отрисовке.
 *  • GlassSurface — рисует этот слой под собой со сдвигом и размытием, сверху — тонировка, блик и светлая кромка.
 * Размытие работает на Android 12+ (RenderEffect). На старых версиях панель просто плотнее и тоже читается.
 */

@Stable
class GlassState {
    var layer: GraphicsLayer? by mutableStateOf(null)
    var sourcePos by mutableStateOf(Offset.Zero)
    internal var recording = false
    internal var recorded = false
}

// Защита от вложенных GraphicsLayer.record (например, при переходах или вложенных экранах) —
// Android RenderNode не допускает запись одного GraphicsLayer внутри записи другого.
private var activeGlassRecordDepth = 0

/** Отступ снизу, чтобы последний элемент списка не прятался под нижней панелью. */
val LocalBottomInset = staticCompositionLocalOf { 0.dp }

val glassBlurSupported: Boolean get() = Build.VERSION.SDK_INT >= 31

fun Modifier.glassSource(state: GlassState): Modifier = this
    .onGloballyPositioned { state.sourcePos = it.positionInRoot() }
    .then(GlassSourceElement(state))

@Composable
private fun rememberLayerFor(state: GlassState): GraphicsLayer {
    val l = rememberGraphicsLayer()
    SideEffect {
        if (state.layer !== l) {
            state.layer = l
            state.recorded = false
        }
    }
    DisposableEffect(l) {
        onDispose {
            if (state.layer === l) {
                state.layer = null
                state.recorded = false
            }
        }
    }
    return l
}

private fun GlassSourceElement(state: GlassState): Modifier = Modifier.drawWithContent {
    val layer = state.layer
    if (layer == null || activeGlassRecordDepth > 0 || state.recording) {
        drawContent()
        return@drawWithContent
    }
    activeGlassRecordDepth++
    state.recording = true
    try {
        layer.record { this@drawWithContent.drawContent() }
        state.recorded = true
    } finally {
        state.recording = false
        activeGlassRecordDepth--
    }
    drawLayer(layer)
}

/** Слой нужно создать внутри композиции — вызовите один раз там, где создаётся GlassState. */
@Composable
fun rememberGlassState(): GlassState {
    val st = remember { GlassState() }
    rememberLayerFor(st)
    return st
}

@Composable
fun GlassSurface(
    state: GlassState?,
    shape: Shape,
    modifier: Modifier = Modifier,
    blur: Dp = 24.dp,
    tintColor: Color? = null,
    tintAlpha: Float? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val t = LocalAppTheme.current
    var myPos by remember { mutableStateOf(Offset.Zero) }
    val blurReady = state != null && glassBlurSupported && state.layer != null && state.recorded && !state.recording
    val alpha = tintAlpha ?: if (blurReady) (if (t.dark) 0.50f else 0.58f) else 0.90f
    val tint = (tintColor ?: Color(t.background)).copy(alpha = alpha)
    val edge = Brush.verticalGradient(
        if (t.dark) listOf(
            Color.White.copy(alpha = 0.34f),
            Color.White.copy(alpha = 0.08f),
            Color.White.copy(alpha = 0.18f)
        ) else listOf(
            Color.White.copy(alpha = 0.94f),
            Color.White.copy(alpha = 0.36f),
            Color.White.copy(alpha = 0.68f)
        )
    )
    val highlight = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (t.dark) 0.14f else 0.46f),
            Color.Transparent,
            Color(t.accent).copy(alpha = if (t.dark) 0.06f else 0.04f)
        )
    )
    Box(
        modifier
            .shadow(20.dp, shape, ambientColor = Color.Black.copy(alpha = 0.26f), spotColor = Color.Black.copy(alpha = 0.26f))
            .clip(shape)
            .onGloballyPositioned { myPos = it.positionInRoot() }
    ) {
        // 1. Размытое отражение того, что под панелью
        if (blurReady) Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    val r = blur.toPx()
                    renderEffect = if (r > 0.5f && size.width > 0f && size.height > 0f) BlurEffect(r, r, TileMode.Clamp) else null
                    clip = true
                }
                .drawBehind {
                    val s = state ?: return@drawBehind
                    if (s.recording || !s.recorded) return@drawBehind
                    val l = s.layer ?: return@drawBehind
                    translate(s.sourcePos.x - myPos.x, s.sourcePos.y - myPos.y) { drawLayer(l) }
                }
        )
        // 2. Тонировка, многослойный блик и стеклянная кромка с верхней подсветкой
        Box(
            Modifier.matchParentSize()
                .background(tint)
                .background(highlight)
                .border(0.9.dp, edge, shape)
        )
        content()
    }
}

// ============================== Нижняя панель ==============================

/** Вкладка: свой значок «Иллюзии»; у выбранной он акцентный (с заливкой). */
enum class Tab(val screen: Screen, val icon: String, val key: String) {
    CHATS(Screen.Chats, "ChatBubble", "tab_chats"),
    CONTACTS(Screen.Contacts, "People", "tab_contacts"),
    SETTINGS(Screen.Settings, "Settings", "tab_settings"),
    PROFILE(Screen.Profile, "AccountCircle", "tab_profile");

    companion object {
        fun of(s: Screen): Tab? = entries.firstOrNull { it.screen == s }
    }
}

const val BOTTOM_BAR_HEIGHT = 60

/** Компактная плавающая «пилюля» по центру, ширина — по содержимому, а не на весь экран. */
@Composable
fun GlassBottomBar(state: GlassState?, current: Tab, unread: Int, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val accent = Color(t.accent)
    val pill = RoundedCornerShape(50)
    val fallbackAlpha = if (state == null) (if (t.dark) 0.78f else 0.84f) else null
    GlassSurface(state, pill, modifier.navigationBarsPadding().padding(bottom = 12.dp).height(BOTTOM_BAR_HEIGHT.dp),
        blur = 26.dp, tintAlpha = fallbackAlpha) {
        Row(Modifier.fillMaxHeight().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Tab.entries.forEach { tab ->
                val sel = tab == current
                val prog = remember(tab) { Animatable(if (sel) 1f else 0f) }
                LaunchedEffect(sel) { prog.animateTo(if (sel) 1f else 0f, tween(420, easing = FastOutSlowInEasing)) }
                val p = prog.value
                val haze = sin(p * PI.toFloat()).coerceIn(0f, 1f)
                val fg = lerp(Color(t.secondary), accent, p)
                val capsuleBrush = Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = p * if (t.dark) 0.30f else 0.20f),
                        accent.copy(alpha = p * if (t.dark) 0.14f else 0.08f)
                    )
                )
                val capsuleEdge = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = p * if (t.dark) 0.28f else 0.72f),
                        accent.copy(alpha = p * 0.22f)
                    )
                )
                val scale by animateFloatAsState(if (sel) 1.05f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "tabsc")
                Box(
                    Modifier
                        .width(68.dp)
                        .fillMaxHeight()
                        .clip(pill)
                        .background(capsuleBrush)
                        .then(if (p > 0.02f) Modifier.border(0.75.dp, capsuleEdge, pill) else Modifier)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                        Box {
                            Icon(Ic.get(tab.icon, emphasized = sel), null, tint = fg, modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    alpha = 1f - haze * 0.35f
                                    scaleX = 1f - haze * 0.14f
                                    scaleY = 1f - haze * 0.14f
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        renderEffect = if (haze > 0.02f && size.width > 0f && size.height > 0f) {
                                            val b = haze * 7f
                                            android.graphics.RenderEffect
                                                .createBlurEffect(b, b, android.graphics.Shader.TileMode.CLAMP)
                                                .asComposeRenderEffect()
                                        } else null
                                    }
                                })
                            if (tab == Tab.CHATS && unread > 0) Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-4).dp).clip(CircleShape)
                                    .background(Color(0xFFE53935))
                                    .border(1.dp, Color(t.background).copy(alpha = 0.85f), CircleShape)
                                    .padding(horizontal = 4.dp)
                            ) { Text(if (unread > 99) "99+" else "$unread", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                        }
                        Text(s[tab.key], color = fg, fontSize = 10.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Круглая стеклянная кнопка (например, «Новый чат» над нижней панелью). */
@Composable
fun GlassFab(state: GlassState?, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    GlassSurface(state, CircleShape, modifier.size(58.dp)) {
        // Градиент акцент → производный оттенок вместо плоского цвета — более «флагманский» вид кнопки.
        val grad = Brush.linearGradient(listOf(Color(t.accent).copy(alpha = 0.82f), Color(t.accentGradientEnd()).copy(alpha = 0.82f)))
        Box(Modifier.matchParentSize().background(grad).clickable(onClick = onClick),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White)
        }
    }
}
