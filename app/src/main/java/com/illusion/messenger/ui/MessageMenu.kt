package com.illusion.messenger.ui

import androidx.compose.foundation.layout.height
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.theme.IllusionTheme
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.ui.icons.Ic
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// ============================== Ответ свайпом ==============================

/**
 * Свайп по сообщению влево — ответить, как в Telegram. Справа появляется значок ↩,
 * на пороге — лёгкая вибрация, отпустили — сообщение уходит в «Ответ».
 * Свайп вправо не трогаем: это «Назад» из чата.
 */
@Composable
fun SwipeToReply(enabled: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
    val t = LocalAppTheme.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dx = remember { Animatable(0f) }
    val trigger = with(LocalDensity.current) { 64.dp.toPx() }
    // Небольшой пружинный "попап" иконки в момент, когда свайп реально взводится (armed) —
    val armedPop = remember { Animatable(1f) }
    var armed by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth().pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var total = 0f
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { ch, over ->
                if (over < 0f) { ch.consume(); total = over }      // только влево
            } ?: return@awaitEachGesture
            armed = false
            fun show() {
                // после порога — «резинка»: тянется, но всё тяжелее
                val v = if (-total <= trigger) total else -(trigger + (-total - trigger) * 0.35f)
                scope.launch(start = CoroutineStart.UNDISPATCHED) { dx.snapTo(v) }
            }
            show()
            horizontalDrag(start.id) { ch ->
                total = (total + ch.positionChange().x).coerceAtMost(0f)
                ch.consume()
                val now = -total >= trigger
                if (now && !armed) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        armedPop.snapTo(1.5f); armedPop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessHigh))
                    }
                }
                armed = now
                show()
            }
            if (armed) onReply()
            armed = false
            scope.launch { dx.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)) }
        }
    }) {
        val p = (-dx.value / trigger).coerceIn(0f, 1f)
        if (dx.value < -1f) Box(
            Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).size(34.dp)
                .graphicsLayer { scaleX = (0.4f + 0.6f * p) * armedPop.value; scaleY = (0.4f + 0.6f * p) * armedPop.value; alpha = p }
                .clip(CircleShape).background(Color(t.accent).copy(alpha = if (armed) 0.95f else 0.35f)),
            contentAlignment = Alignment.Center
        ) { Icon(Ic.Reply, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        Box(Modifier.graphicsLayer { translationX = dx.value }) { content() }
    }
}

// ============================== Стеклянное меню сообщения ==============================

/**
 * Пункт меню сообщения: цветной значок, название и пояснение под ним.
 * children — вложенные подпункты (открываются на месте карточки со стрелкой «назад»);
 * onClick == null и нет children — строка-сведение (без нажатия).
 */
class MenuAction(
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null,
    val tint: Color? = null,
    val danger: Boolean = false,
    val children: List<MenuAction>? = null,
    val onClick: (() -> Unit)? = null
)

/** Палитра значков меню — у каждого действия свой цвет, как в iOS / Telegram. */
object MenuColors {
    val Reply = Color(0xFF3390EC); val Copy = Color(0xFF26A69A); val Edit = Color(0xFFFB8C00)
    val Share = Color(0xFF43A047); val Sticker = Color(0xFFAB47BC); val Info = Color(0xFF7E57C2)
    val Call = Color(0xFF00ACC1); val Delete = Color(0xFFE53935); val Open = Color(0xFF5C6BC0)
}

/** «Жидкое стекло» поверх размытого чата: полупрозрачная заливка, блик сверху, светлая кромка, мягкая тень. */
fun Modifier.glassPanel(t: IllusionTheme, shape: Shape): Modifier = this
    .shadow(22.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
    .clip(shape)
    .background(Color(t.background).copy(alpha = if (t.dark) 0.62f else 0.72f))
    .background(Brush.verticalGradient(listOf(
        Color.White.copy(alpha = if (t.dark) 0.12f else 0.45f), Color.Transparent, Color.White.copy(alpha = if (t.dark) 0.04f else 0.10f))))
    .border(0.8.dp, if (t.dark) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.85f), shape)

/**
 * Меню по нажатию на сообщение, как в Telegram: чат размыт и затемнён, само сообщение остаётся чётким,
 * над ним — реакции, под ним — стеклянная карточка с действиями. Если места не хватает, всё сдвигается вверх.
 * row — границы строки сообщения, bubble — границы самого «пузыря» (в координатах экрана), origin — левый верх экрана чата.
 */
@Composable
fun GlassMessageMenu(
    row: Rect, bubble: Rect, origin: Offset, alignEnd: Boolean,
    reactions: List<String>, myReaction: String?, onReact: ((String) -> Unit)?,
    groups: List<List<MenuAction>>, onDismiss: () -> Unit,
    message: @Composable () -> Unit
) {
    val t = LocalAppTheme.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)) }
    BackHandler { onDismiss() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val pad = with(density) { 12.dp.toPx() }
        val gap = with(density) { 8.dp.toPx() }
        var reactW by remember { mutableFloatStateOf(0f) }
        var reactH by remember { mutableFloatStateOf(0f) }
        var cardW by remember { mutableFloatStateOf(0f) }
        var cardH by remember { mutableFloatStateOf(0f) }

        val r = row.translate(-origin.x, -origin.y)
        val b = bubble.translate(-origin.x, -origin.y)
        val hasReact = onReact != null
        val msgH = r.height.coerceAtMost(boxH * 0.42f)
        val reactBlock = if (hasReact) reactH + gap else 0f
        val total = reactBlock + msgH + gap + cardH
        val top = (r.top - reactBlock).coerceIn(pad, (boxH - pad - total).coerceAtLeast(pad))
        val msgTop = top + reactBlock
        val cardTop = msgTop + msgH + gap
        fun xFor(w: Float) = (if (alignEnd) b.right - w else b.left).coerceIn(pad, (boxW - pad - w).coerceAtLeast(pad))
        val ready = cardH > 0f && (!hasReact || reactH > 0f)
        val a = appear.value

        // Затемнение. Забирает все касания: ни свайп «Назад», ни список под ним не сработают
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.30f * a)).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false).consume()
                do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
                onDismiss()
            }
        })

        // Само сообщение — чёткое, на том же месте (или чуть выше, если не хватает места)
        Box(Modifier.offset { IntOffset(r.left.roundToInt(), msgTop.roundToInt()) }
            .width(with(density) { r.width.toDp() }).heightIn(max = with(density) { msgH.toDp() }).clipToBounds()
            .graphicsLayer { scaleX = 0.97f + 0.03f * a; scaleY = 0.97f + 0.03f * a }) { message() }

        // Реакции
        if (onReact != null) Row(
            Modifier.offset { IntOffset(xFor(reactW).roundToInt(), top.roundToInt()) }
                .onSizeChanged { reactW = it.width.toFloat(); reactH = it.height.toFloat() }
                .graphicsLayer {
                    alpha = if (ready) a else 0f; scaleX = 0.6f + 0.4f * a; scaleY = 0.6f + 0.4f * a
                    transformOrigin = TransformOrigin(if (alignEnd) 1f else 0f, 1f)
                }
                .glassPanel(t, RoundedCornerShape(28.dp)).padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            reactions.forEach { e ->
                val sel = myReaction == e
                val tapScope = rememberCoroutineScope()
                val tapScale = remember(e) { Animatable(1f) }
                val ghostY = remember(e) { Animatable(0f) }
                val ghostAlpha = remember(e) { Animatable(0f) }
                val ghostScale = remember(e) { Animatable(1f) }
                var showGhost by remember(e) { mutableStateOf(false) }
                Box(Modifier.size(42.dp).clip(CircleShape)
                    .background(if (sel) Color(t.accent).copy(alpha = 0.25f) else Color.Transparent)
                    .graphicsLayer { scaleX = tapScale.value; scaleY = tapScale.value }
                    .clickable {
                        // Лёгкий тактильный отклик на сам тап по эмодзи, до визуальной анимации.
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onReact(e)
                        // "Призрак" — полупрозрачная копия эмодзи всплывает вверх и тает, а сам
                        // значок в этот момент слегка сжимается (отклик на тап), прежде чем меню
                        // закроется — визуально сообщение "эта реакция улетела к сообщению".
                        showGhost = true
                        tapScope.launch {
                            tapScale.animateTo(0.82f, tween(110))
                            tapScale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
                        }
                        tapScope.launch {
                            ghostY.snapTo(0f); ghostAlpha.snapTo(1f); ghostScale.snapTo(0.8f)
                            launch { ghostY.animateTo(-46f, tween(480, easing = FastOutSlowInEasing)) }
                            launch { ghostScale.animateTo(1.3f, tween(480, easing = FastOutSlowInEasing)) }
                            ghostAlpha.animateTo(0f, tween(420, delayMillis = 60))
                            onDismiss()
                        }
                    }, contentAlignment = Alignment.Center) {
                    val noto = if (NotoEmoji.volumetric) NotoEmoji.byText[e] else null
                    if (noto != null) NotoStatic(noto, 30.dp) else Text(e, fontSize = 24.sp)
                    if (showGhost) Text(
                        e, fontSize = 24.sp,
                        modifier = Modifier.graphicsLayer {
                            translationY = ghostY.value; alpha = ghostAlpha.value
                            scaleX = ghostScale.value; scaleY = ghostScale.value
                        }
                    )
                }
            }
        }

        // Действия: группы в стеклянной карточке, подпункты открываются на её месте
        var path by remember { mutableStateOf<List<MenuAction>>(emptyList()) }
        val current = path.lastOrNull()
        Column(
            Modifier.offset { IntOffset(xFor(cardW).roundToInt(), cardTop.roundToInt()) }
                .onSizeChanged { cardW = it.width.toFloat(); cardH = it.height.toFloat() }
                .graphicsLayer {
                    alpha = if (ready) a else 0f; scaleX = 0.8f + 0.2f * a; scaleY = 0.8f + 0.2f * a
                    transformOrigin = TransformOrigin(if (alignEnd) 1f else 0f, 0f)
                }
                .width(268.dp).glassPanel(t, RoundedCornerShape(24.dp)).animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                .padding(vertical = 6.dp)
        ) {
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    val deeper = targetState != null && (initialState == null || targetState in (initialState?.children ?: emptyList()))
                    val dir = if (deeper) 1 else -1
                    (slideInHorizontally { it / 3 * dir } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 * dir } + fadeOut())
                },
                label = "submenu"
            ) { node ->
                Column {
                    if (node == null) {
                        groups.filter { it.isNotEmpty() }.forEachIndexed { gi, g ->
                            if (gi > 0) GroupGap(t)
                            g.forEach { act -> MenuRow(act, onOpen = { path = path + act }, onDismiss = onDismiss) }
                        }
                    } else {
                        // Шапка подменю: ‹ Название
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(16.dp))
                                .clickable { path = path.dropLast(1) }.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Ic.ArrowBack, null, tint = Color(t.accent), modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(node.label, color = Color(t.text), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        GroupGap(t)
                        node.children.orEmpty().forEach { act -> MenuRow(act, onOpen = { path = path + act }, onDismiss = onDismiss) }
                    }
                }
            }
        }
    }
}

/** Тонкий разделитель между группами пунктов. */
@Composable
private fun GroupGap(t: IllusionTheme) {
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(6.dp).background(Color(t.secondary).copy(alpha = if (t.dark) 0.14f else 0.08f)))
}

/** Строка меню: значок в цветной плашке, название, пояснение и «›», если есть подпункты. */
@Composable
private fun MenuRow(act: MenuAction, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val t = LocalAppTheme.current
    val tint = act.tint ?: if (act.danger) MenuColors.Delete else Color(t.accent)
    val clickable = act.children != null || act.onClick != null
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(RoundedCornerShape(16.dp))
            .then(if (clickable) Modifier.clickable {
                if (act.children != null) onOpen() else { onDismiss(); act.onClick?.invoke() }
            } else Modifier)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = if (t.dark) 0.26f else 0.14f)),
            contentAlignment = Alignment.Center) {
            Icon(act.icon, null, tint = tint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(act.label, color = if (act.danger) MenuColors.Delete else Color(t.text), fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            if (act.subtitle != null) Text(act.subtitle, color = Color(t.secondary), fontSize = 12.sp, maxLines = 2, lineHeight = 15.sp)
        }
        if (act.children != null) Icon(Ic.ChevronRight, null, tint = Color(t.secondary), modifier = Modifier.size(18.dp))
    }
}
