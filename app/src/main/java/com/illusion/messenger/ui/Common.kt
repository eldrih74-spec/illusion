package com.illusion.messenger.ui

import com.illusion.messenger.ui.icons.Ic
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.TextUnit
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.theme.TitleIdleAnim
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.roundToInt
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.mutableFloatStateOf
import com.illusion.messenger.data.Avatars
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.theme.accentGradientEnd
import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Шапка в стиле Telegram с опциональным встроенным поиском. */
@Composable
fun TgTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    onTitleClick: (() -> Unit)? = null,
    /** Свой подзаголовок вместо текста (например, «записывает голосовое…» с живым значком). */
    subtitleContent: (@Composable () -> Unit)? = null,
    /** Значок рядом с заголовком (см. NameBadge). */
    titleBadge: (@Composable () -> Unit)? = null,
    /** Свой композабл вместо обычного Text(title) — например, анимация появления. */
    titleContent: (@Composable () -> Unit)? = null,
    /** Встроенный поиск в шапке. */
    searchActive: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: ((String) -> Unit)? = null,
    onSearchClose: (() -> Unit)? = null,
    searchPlaceholder: String = "",
    searchTrailing: (@Composable RowScope.() -> Unit)? = null,
    /** Живое «жидкое стекло» (например, плавающая шапка поверх обоев и ленты чата). */
    glass: GlassState? = null,
    glassLook: Boolean = glass != null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val t = LocalAppTheme.current
    val fg = if (glassLook) Color(t.text) else Color.White
    val subFg = if (glassLook) Color(t.secondary) else Color.White.copy(alpha = 0.7f)
    val pillBg = if (glassLook) Color(t.text).copy(alpha = 0.08f) else Color.White.copy(alpha = 0.16f)
    val hintFg = if (glassLook) Color(t.secondary) else Color.White.copy(alpha = 0.65f)
    val content: @Composable () -> Unit = {
        AnimatedContent(
            targetState = searchActive && onSearchQueryChange != null,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "topbar_search"
        ) { isSearch ->
            if (isSearch && onSearchQueryChange != null) {
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onSearchClose?.invoke() }) {
                        Icon(Ic.ArrowBack, contentDescription = null, tint = fg)
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(pillBg)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    searchPlaceholder,
                                    color = hintFg,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                textStyle = TextStyle(color = fg, fontSize = 15.sp),
                                cursorBrush = SolidColor(if (glassLook) Color(t.accent) else Color.White),
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            Icon(
                                Ic.Close,
                                contentDescription = null,
                                tint = fg.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .clickable { onSearchQueryChange("") }
                            )
                        }
                    }
                    if (searchTrailing != null) searchTrailing()
                    else Spacer(Modifier.width(8.dp))
                }
            } else {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Ic.ArrowBack, contentDescription = null, tint = fg)
                    } else Spacer(Modifier.width(12.dp))
                    if (leading != null) { leading(); Spacer(Modifier.width(10.dp)) }
                    Column(Modifier.weight(1f).then(if (onTitleClick != null) Modifier.clickable(onClick = onTitleClick) else Modifier)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (titleContent != null) titleContent()
                            else Text(title, color = fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            titleBadge?.invoke()
                        }
                        if (subtitleContent != null) subtitleContent()
                        else if (subtitle != null) Text(subtitle, color = subFg, fontSize = 13.sp, maxLines = 1)
                    }
                    actions()
                }
            }
        }
    }
    if (glassLook) {
        val alpha = if (glass == null) (if (t.dark) 0.72f else 0.78f) else null
        GlassSurface(glass, RoundedCornerShape(24.dp), Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), blur = 24.dp, tintAlpha = alpha) {
            content()
        }
    } else {
        Surface(color = Color(t.primary), shape = RectangleShape, shadowElevation = 0.dp) {
            content()
        }
    }
}

/**
 * Иллюзорная анимация появления заголовка: буквы материализуются из лёгкого размытия
 * с нарастающим масштабом и всплытием, вразбивку по буквам, а затем по всему слову
 * проходит мягкий световой блик — ощущение «проявляющегося из воздуха» текста.
 * Используется на главном экране чатов для заголовка "Иллюзия".
 */
@Composable
fun IllusionAppear(
    text: String,
    modifier: Modifier = Modifier,
    idleAnim: TitleIdleAnim = IllusionApp.instance.themes.titleIdleAnim,
    skipEntrance: Boolean = false,
    fontSize: TextUnit = 19.sp
) {
    val iceColor = Color(0xFFEAF2FF)
    val accentColor = Color(0xFF6FB7FF)
    val auroraColor = Color(0xFFB794FF)
    // text.toList() бьёт строку по UTF-16 code unit — эмодзи вне базовой плоскости (surrogate pair,
    // напр. 🎄/🎃/🐰/🌷) разваливаются на 2 "осиротевших" половинки, каждая рисуется как "?" — отсюда "??" вместо значка.
    // Берём целые code points, чтобы такой эмодзи оставался одним "символом" анимации.
    val letters = remember(text) { text.codePoints().toArray().map { String(Character.toChars(it)) } }
    val letterProgress = remember(text, skipEntrance) {
        letters.map { Animatable(if (skipEntrance) 1f else 0f) }
    }
    val shimmer = remember(text) { Animatable(-0.6f) }
    val scatter = remember(text) {
        letters.mapIndexed { i, _ ->
            val rnd = kotlin.random.Random(text.hashCode() * 31 + i)
            val angle = rnd.nextFloat() * 2f * Math.PI.toFloat()
            val radius = 22f + rnd.nextFloat() * 26f
            Offset(cos(angle) * radius, sin(angle) * radius)
        }
    }

    // Непрерывная фаза для режимов ожидания (волна, дыхание, северное сияние).
    val infinite = rememberInfiniteTransition(label = "title_idle")
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "wave"
    )
    val breathPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val auroraPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "aurora"
    )

    LaunchedEffect(text, idleAnim, skipEntrance) {
        if (!skipEntrance) {
            letterProgress.forEachIndexed { i, anim ->
                launch {
                    delay(i * 70L)
                    anim.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
                }
            }
            delay(letters.size * 70L + 320L)
            shimmer.animateTo(1.6f, tween(900, easing = LinearEasing))
        } else {
            letterProgress.forEach { it.snapTo(1f) }
        }

        when (idleAnim) {
            TitleIdleAnim.SHIMMER -> {
                while (true) {
                    delay(if (skipEntrance) 1100L else 2800L)
                    shimmer.snapTo(-0.4f)
                    shimmer.animateTo(1.4f, tween(1150, easing = FastOutSlowInEasing))
                }
            }
            TitleIdleAnim.GHOST -> {
                while (true) {
                    delay(if (skipEntrance) 1200L else 3200L)
                    letterProgress.forEachIndexed { i, anim ->
                        launch {
                            delay(i * 35L)
                            anim.animateTo(0.45f, tween(380, easing = FastOutSlowInEasing))
                            anim.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
                        }
                    }
                    delay(letters.size * 35L + 950L)
                }
            }
            else -> Unit
        }
    }

    Box(modifier) {
        Row {
            letters.forEachIndexed { i, c ->
                val p = letterProgress.getOrNull(i)?.value ?: 1f
                val off = scatter.getOrNull(i) ?: Offset.Zero

                // Дополнительные сдвиги/цвет для выбранного режима ожидания
                val idleY = if (idleAnim == TitleIdleAnim.WAVE && p >= 0.99f) {
                    sin(wavePhase - i * 0.55f) * 3.5f
                } else 0f
                val idleScale = when {
                    idleAnim == TitleIdleAnim.WAVE && p >= 0.99f -> 1f + 0.04f * cos(wavePhase - i * 0.55f)
                    idleAnim == TitleIdleAnim.BREATH && p >= 0.99f -> 0.98f + 0.04f * breathPhase
                    else -> 1f
                }
                val idleAlpha = if (idleAnim == TitleIdleAnim.BREATH && p >= 0.99f) {
                    0.74f + 0.26f * breathPhase
                } else 1f
                val letterColor = if (idleAnim == TitleIdleAnim.AURORA) {
                    val t = ((sin(auroraPhase - i * 0.45f) + 1f) * 0.5f).coerceIn(0f, 1f)
                    if (t < 0.5f) lerp(iceColor, accentColor, t * 2f)
                    else lerp(accentColor, auroraColor, (t - 0.5f) * 2f)
                } else iceColor

                Box {
                    // Эхо-свечение для режима «Дыхание и свечение»
                    if (idleAnim == TitleIdleAnim.BREATH && p >= 0.99f) {
                        Text(
                            text = c,
                            color = accentColor,
                            fontSize = fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.graphicsLayer {
                                alpha = 0.14f + 0.28f * breathPhase
                                scaleX = 1.05f + 0.05f * breathPhase
                                scaleY = 1.05f + 0.05f * breathPhase
                            }
                        )
                    }
                    // Основная буква — «собирается» из дымки к своему месту, без поворота.
                    Text(
                        text = c,
                        color = letterColor,
                        fontSize = fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.graphicsLayer {
                            alpha = p * idleAlpha
                            scaleX = (0.7f + 0.3f * p) * idleScale
                            scaleY = (0.7f + 0.3f * p) * idleScale
                            translationX = off.x * (1f - p)
                            translationY = off.y * (1f - p) + idleY
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                val blur = (1f - p) * 10f
                                renderEffect = if (blur > 0.2f && size.width > 0f && size.height > 0f) {
                                    android.graphics.RenderEffect
                                        .createBlurEffect(blur, blur, android.graphics.Shader.TileMode.CLAMP)
                                        .asComposeRenderEffect()
                                } else null
                            }
                        }
                    )
                    // Частицы-«эхо» акцентного цвета, растворяющиеся по пути к букве — ощущение собирающейся дымки.
                    if (p < 0.995f) {
                        Text(
                            text = c,
                            color = accentColor,
                            fontSize = fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.graphicsLayer {
                                alpha = (1f - p) * 0.3f
                                scaleX = 0.5f + 0.2f * p
                                scaleY = 0.5f + 0.2f * p
                                translationX = off.x * (1f - p) * 1.7f
                                translationY = off.y * (1f - p) * 1.7f
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                                    val blur2 = (1f - p) * 14f
                                    renderEffect = if (blur2 > 0.2f && size.width > 0f && size.height > 0f) {
                                        android.graphics.RenderEffect
                                            .createBlurEffect(blur2, blur2, android.graphics.Shader.TileMode.CLAMP)
                                            .asComposeRenderEffect()
                                    } else null
                                }
                            }
                        )
                    }
                }
            }
        }
        if (shimmer.value > -0.6f && shimmer.value < 1.55f) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawWithContent {
                        val sweepX = size.width * shimmer.value
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, accentColor.copy(alpha = 0.65f), Color.Transparent),
                                start = Offset(sweepX - 36f, 0f),
                                end = Offset(sweepX + 36f, size.height)
                            ),
                            blendMode = BlendMode.Plus
                        )
                    }
            )
        }
    }
}

private val avatarPalette = listOf(
    0xFFE17076, 0xFF7BC862, 0xFFE5CA77, 0xFF65AADD, 0xFFA695E7, 0xFFEE7AAE, 0xFF6EC9CB, 0xFFFAA774
)

fun avatarColor(id: String) = Color(avatarPalette[(id.hashCode() and 0x7fffffff) % avatarPalette.size])

fun initials(name: String) = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
    .joinToString("") { String(Character.toChars(it.codePointAt(0))).uppercase() }.ifEmpty { "?" }

/** Кадры видео-аватарки (грузятся в фоне); null — нет видео или анимация выключена. */
@Composable
fun rememberAnimAvatar(id: String): Avatars.AnimAvatar? {
    val v = Avatars.version[id] ?: 0
    val on = Avatars.animate
    val st = produceState(if (on) Avatars.cachedAnim(id) else null, id, v, on) {
        value = if (on && Avatars.hasAnim(id)) withContext(Dispatchers.IO) { Avatars.loadAnim(id, v) } else null
    }
    return st.value?.takeIf { it.frames.isNotEmpty() }
}

@Composable
fun Avatar(name: String, id: String, size: Dp = 52.dp, online: Boolean = false, fullScreenView: Boolean = false) {
    val t = LocalAppTheme.current
    val anim = rememberAnimAvatar(id)
    val photo = if (anim == null) Avatars.image(id) else null
    var viewing by remember { mutableStateOf(false) }
    val canView = fullScreenView && ((anim != null && anim.frames.isNotEmpty()) || photo != null)
    // Тонкое градиентное кольцо вокруг аватара (акцент темы → производный оттенок) — лёгкий флагманский штрих,
    // одинаково применяется к фото, анимации и инициалам, не меняя логику различения собеседников по цвету.
    val ring = Brush.linearGradient(listOf(Color(t.accent), Color(t.accentGradientEnd())))
    Box(Modifier.size(size)
        .then(if (canView) Modifier.clickable { viewing = true } else Modifier)
        .border(1.4.dp, ring, CircleShape)
        .padding(1.4.dp)) {
        if (anim != null && anim.frames.isNotEmpty()) {
            val frame by produceState(0, anim) {
                val d = (1000L / anim.fps.coerceAtLeast(1)).coerceAtLeast(16L)
                while (true) { delay(d); value = (value + 1) % anim.frames.size }
            }
            Image(anim.frames[frame.coerceIn(0, anim.frames.lastIndex)], null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape))
        } else if (photo != null) Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
        else Box(Modifier.fillMaxSize().clip(CircleShape).background(avatarColor(id)), contentAlignment = Alignment.Center) {
            Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.38f).sp)
        }
        // Значок «В сети» выравнивался по углу квадратного бокса, а не по окружности самого
        // градиентного кольца — угол квадрата дальше от центра, чем дуга кольца, поэтому значок
        // вылезал за его край. Подтягиваем его по диагонали ровно на величину overflow, чтобы он
        // не выходил за внешний край кольца при любом размере аватара.
        val badgeSize = size * 0.3f
        val ringPad = 1.4.dp
        val axisDist = size / 2f - ringPad - badgeSize / 2f
        val diagDist = axisDist * 1.4142f
        val overflow = (diagDist + badgeSize / 2f) - size / 2f
        val pullIn = if (overflow > 0.dp) overflow / 1.4142f else 0.dp
        if (online) Box(
            Modifier.align(Alignment.BottomEnd).offset(x = -pullIn, y = -pullIn).size(badgeSize).clip(CircleShape)
                .background(Color(t.background)).padding(2.dp).clip(CircleShape)
                .shadow(3.dp, CircleShape, spotColor = Color(0xFF4FCE5D), ambientColor = Color(0xFF4FCE5D))
                .background(Color(0xFF4FCE5D))
        )
    }
    if (canView && viewing) AvatarViewerDialog(anim, photo) { viewing = false }
}

/** Полноэкранный просмотр аватарки: приближение пальцами, для видео-аватарки — живая анимация. */
@Composable
fun AvatarViewerDialog(anim: Avatars.AnimAvatar?, photo: ImageBitmap?, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var ox by remember { mutableFloatStateOf(0f) }
        var oy by remember { mutableFloatStateOf(0f) }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val zoomMod = Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (!zoom.isFinite() || zoom <= 0f) return@detectTransformGestures
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        if (scale > 1f) {
                            if (pan.x.isFinite()) ox += pan.x
                            if (pan.y.isFinite()) oy += pan.y
                        } else { ox = 0f; oy = 0f }
                    }
                }
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = ox; translationY = oy }
            if (anim != null && anim.frames.isNotEmpty()) {
                val frame by produceState(0, anim) {
                    val d = (1000L / anim.fps.coerceAtLeast(1)).coerceAtLeast(16L)
                    while (true) { delay(d); value = (value + 1) % anim.frames.size }
                }
                Image(anim.frames[frame.coerceIn(0, anim.frames.lastIndex)], null, contentScale = ContentScale.Fit, modifier = zoomMod)
            } else if (photo != null) {
                Image(photo, null, contentScale = ContentScale.Fit, modifier = zoomMod)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.padding(6.dp)) {
                Icon(Ic.Close, null, tint = Color.White)
            }
        }
    }
}

@Composable
fun SectionHeader(text: String) {
    Text(text, color = Color(LocalAppTheme.current.accent), fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
        modifier = Modifier.padding(start = 16.dp, top = 18.dp, bottom = 6.dp, end = 16.dp))
}

/** Иконка в скруглённой цветной плашке — как в настройках Telegram. */
@Composable
fun IconTile(icon: ImageVector) {
    val t = LocalAppTheme.current
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(11.dp))
            .background(Color(t.accent).copy(alpha = if (t.dark) 0.22f else 0.12f)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = null, tint = Color(t.accent), modifier = Modifier.size(20.dp)) }
}

/** Скруглённая «подложка» строки: нажатие подсвечивает пилюлю, а не прямоугольник во всю ширину. */
fun Modifier.roundedRow(): Modifier = this.fillMaxWidth().padding(horizontal = 8.dp, vertical = 1.dp).clip(RoundedCornerShape(16.dp))

@Composable
fun SettingsItem(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Row(
        Modifier.roundedRow().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = Color(t.text), fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = Color(t.secondary), fontSize = 13.sp)
        }
    }
}

/** Диаграмма (круг оттенок/насыщенность) + яркость + ввод HEX. */
@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val s = LocalStrings.current
    val start = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var h by remember { mutableFloatStateOf(start[0].coerceIn(0f, 360f)) }
    var sat by remember { mutableFloatStateOf(start[1].coerceIn(0f, 1f)) }
    var v by remember { mutableFloatStateOf(start[2].coerceIn(0f, 1f)) }
    val color = Color.hsv(h, sat, v)
    var hex by remember { mutableStateOf(String.format("%06X", initial and 0xFFFFFF)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(color.toArgb()) }) { Text(s["save"]) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s["cancel"]) } },
        title = { Text(s["pick_color"]) },
        text = {
            Column {
                Box(
                    Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(color)
                        .border(1.dp, Color.Gray.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ColorWheel(hue = h, sat = sat) { nh, ns -> h = nh; sat = ns; hex = hexOf(h, sat, v) }
                }
                Spacer(Modifier.height(6.dp))
                Text(s["color_wheel_hint"], fontSize = 11.sp, color = Color.Gray)
                Spacer(Modifier.height(4.dp))
                Text("V"); Slider(value = v, onValueChange = { v = it; hex = hexOf(h, sat, v) })
                OutlinedTextField(
                    value = hex,
                    onValueChange = { nv ->
                        hex = nv.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                        if (hex.length == 6) {
                            val arr = FloatArray(3)
                            android.graphics.Color.colorToHSV(android.graphics.Color.parseColor("#$hex"), arr)
                            h = arr[0].coerceIn(0f, 360f)
                            sat = arr[1].coerceIn(0f, 1f)
                            v = arr[2].coerceIn(0f, 1f)
                        }
                    },
                    label = { Text("HEX") }, prefix = { Text("#") }, singleLine = true
                )
            }
        }
    )
}

private fun hexOf(h: Float, s: Float, v: Float) = String.format("%06X", Color.hsv(h, s, v).toArgb() and 0xFFFFFF)

/**
 * Круговая диаграмма выбора оттенка и насыщенности: угол вокруг центра — оттенок (0..360°),
 * расстояние от центра — насыщенность (0..1). Яркость сюда не влияет (диск рисуется при value=1,
 * чтобы не становиться неразличимо тёмным) — её настраивает отдельный слайдер ниже.
 * Касание или перетаскивание пальцем в любой точке круга сразу меняют цвет.
 */
@Composable
private fun ColorWheel(hue: Float, sat: Float, size: Dp = 220.dp, onPick: (Float, Float) -> Unit) {
    val density = LocalDensity.current
    val bitmap = remember { buildHueSatWheel(160) }
    var layoutSize by remember { mutableStateOf(IntSize.Zero) }
    val markerDp = 16.dp
    val markerPxHalf = with(density) { (markerDp / 2).roundToPx() }

    Box(
        Modifier
            .size(size)
            .onSizeChanged { layoutSize = it }
            .pointerInput(Unit) {
                fun handle(pos: Offset) {
                    val cx = this.size.width / 2f
                    val cy = this.size.height / 2f
                    val radius = minOf(cx, cy)
                    if (radius <= 0f) return
                    val dx = pos.x - cx
                    val dy = pos.y - cy
                    val r = sqrt(dx * dx + dy * dy).coerceAtMost(radius)
                    val angle = ((atan2(dy, dx) * 180f / kotlin.math.PI.toFloat() + 360f) % 360f).coerceIn(0f, 359.999f)
                    onPick(angle, (r / radius).coerceIn(0f, 1f))
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    handle(down.position)
                    drag(down.id) { change -> handle(change.position); change.consume() }
                }
            }
    ) {
        Image(bitmap, null, Modifier.fillMaxSize().clip(CircleShape))
        if (layoutSize.width > 0 && layoutSize.height > 0) {
            val cx = layoutSize.width / 2f
            val cy = layoutSize.height / 2f
            val radius = minOf(cx, cy)
            val angleRad = hue.coerceIn(0f, 360f) * (kotlin.math.PI.toFloat() / 180f)
            val r = sat.coerceIn(0f, 1f) * radius
            val mx = (cx + r * cos(angleRad)).roundToInt()
            val my = (cy + r * sin(angleRad)).roundToInt()
            Box(
                Modifier
                    .offset { IntOffset(mx - markerPxHalf, my - markerPxHalf) }
                    .size(markerDp)
                    .clip(CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )
        }
    }
}

/** Диск оттенок/насыщенность sizePx×sizePx, вычисляется один раз (кэшируется через remember). */
private fun buildHueSatWheel(sizePx: Int): ImageBitmap {
    val bmp = android.graphics.Bitmap.createBitmap(sizePx, sizePx, android.graphics.Bitmap.Config.ARGB_8888)
    val pixels = IntArray(sizePx * sizePx)
    val center = sizePx / 2f
    val hsv = floatArrayOf(0f, 0f, 1f)
    for (y in 0 until sizePx) {
        for (x in 0 until sizePx) {
            val dx = x + 0.5f - center
            val dy = y + 0.5f - center
            val r = sqrt(dx * dx + dy * dy)
            pixels[y * sizePx + x] = if (r > center) 0 else {
                hsv[0] = ((atan2(dy, dx) * 180f / kotlin.math.PI.toFloat() + 360f) % 360f).coerceIn(0f, 359.999f)
                hsv[1] = (r / center).coerceIn(0f, 1f)
                android.graphics.Color.HSVToColor(hsv)
            }
        }
    }
    bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
    return bmp.asImageBitmap()
}

fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

fun copyToClipboard(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText("illusion", text))
}

fun readClipboard(ctx: Context): String =
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""

fun formatTime(ts: Long): String {
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = ts }
    val sameDay = now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)
    return SimpleDateFormat(if (sameDay) "HH:mm" else "dd.MM.yy", Locale.getDefault()).format(Date(ts))
}

fun formatDuration(ms: Long): String {
    val sec = (ms / 1000).coerceAtLeast(0L)
    return "%d:%02d".format(sec / 60, sec % 60)
}
