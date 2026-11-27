package com.illusion.messenger.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.illusion.messenger.theme.LocalAppTheme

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
}

/** Отступ снизу, чтобы последний элемент списка не прятался под нижней панелью. */
val LocalBottomInset = staticCompositionLocalOf { 0.dp }

val glassBlurSupported: Boolean get() = Build.VERSION.SDK_INT >= 31

fun Modifier.glassSource(state: GlassState): Modifier = this
    .onGloballyPositioned { state.sourcePos = it.positionInRoot() }
    .then(GlassSourceElement(state))

@Composable
private fun rememberLayerFor(state: GlassState): GraphicsLayer {
    val l = rememberGraphicsLayer()
    if (state.layer !== l) state.layer = l
    return l
}

private fun GlassSourceElement(state: GlassState): Modifier = Modifier.drawWithContent {
        val layer = state.layer
        if (layer == null) { drawContent(); return@drawWithContent }
        layer.record { this@drawWithContent.drawContent() }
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
    blur: Dp = 22.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val t = LocalAppTheme.current
    var myPos by remember { mutableStateOf(Offset.Zero) }
    val tint = Color(t.background).copy(alpha = if (glassBlurSupported && state != null) (if (t.dark) 0.55f else 0.62f) else 0.92f)
    val edge = if (t.dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.75f)
    val highlight = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (t.dark) 0.10f else 0.35f), Color.Transparent, Color.White.copy(alpha = if (t.dark) 0.03f else 0.08f))
    )
    Box(
        modifier
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .clip(shape)
            .onGloballyPositioned { myPos = it.positionInRoot() }
    ) {
        // 1. Размытое отражение того, что под панелью
        if (state != null && glassBlurSupported) Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    val r = blur.toPx()
                    renderEffect = BlurEffect(r, r, TileMode.Clamp)
                    clip = true
                }
                .drawBehind {
                    val l = state.layer ?: return@drawBehind
                    translate(state.sourcePos.x - myPos.x, state.sourcePos.y - myPos.y) { drawLayer(l) }
                }
        )
        // 2. Тонировка, блик сверху и светлая кромка — «стекло»
        Box(Modifier.matchParentSize().background(tint).background(highlight).border(0.8.dp, edge, shape))
        content()
    }
}

// ============================== Нижняя панель ==============================

enum class Tab(val screen: Screen, val icon: ImageVector, val key: String) {
    CHATS(Screen.Chats, Icons.Filled.ChatBubble, "tab_chats"),
    CONTACTS(Screen.Contacts, Icons.Filled.Contacts, "tab_contacts"),
    SETTINGS(Screen.Settings, Icons.Filled.Settings, "tab_settings"),
    PROFILE(Screen.Profile, Icons.Filled.AccountCircle, "tab_profile");

    companion object {
        fun of(s: Screen): Tab? = entries.firstOrNull { it.screen == s }
    }
}

const val BOTTOM_BAR_HEIGHT = 64

@Composable
fun GlassBottomBar(state: GlassState, current: Tab, unread: Int, modifier: Modifier = Modifier, onSelect: (Tab) -> Unit) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val accent = Color(t.accent)
    val pill = RoundedCornerShape(50)
    GlassSurface(
        state, pill,
        modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 10.dp).fillMaxWidth().height(BOTTOM_BAR_HEIGHT.dp)
    ) {
        Row(Modifier.fillMaxWidth().fillMaxHeight().padding(5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Tab.entries.forEach { tab ->
                val sel = tab == current
                val bg by animateColorAsState(if (sel) accent.copy(alpha = if (t.dark) 0.28f else 0.16f) else Color.Transparent, label = "tabbg")
                val fg by animateColorAsState(if (sel) accent else Color(t.secondary), label = "tabfg")
                val scale by animateFloatAsState(if (sel) 1.08f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "tabsc")
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(pill).background(bg)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(tab) },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                        Box {
                            Icon(tab.icon, null, tint = fg, modifier = Modifier.size(24.dp))
                            if (tab == Tab.CHATS && unread > 0) Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp).clip(CircleShape)
                                    .background(Color(0xFFE53935)).padding(horizontal = 5.dp, vertical = 1.dp)
                            ) { Text(if (unread > 99) "99+" else "$unread", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
                        }
                        Text(s[tab.key], color = fg, fontSize = 11.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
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
        Box(Modifier.matchParentSize().background(Color(t.accent).copy(alpha = 0.78f)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White)
        }
    }
}
