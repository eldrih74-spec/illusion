package com.illusion.messenger.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.key
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.scaleIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleOut
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import kotlin.math.abs
import kotlin.math.roundToInt
import android.content.ContentUris
import android.graphics.BitmapFactory
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import kotlinx.coroutines.CancellationException
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import com.illusion.messenger.ui.icons.Ic
import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.ChatMessage
import com.illusion.messenger.data.MsgKind
import com.illusion.messenger.data.MsgStatus
import com.illusion.messenger.data.TRASH_ID
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.i18n.Strings
import com.illusion.messenger.media.AudioPlayer
import com.illusion.messenger.media.PlaybackSpeed
import com.illusion.messenger.media.Images
import com.illusion.messenger.media.VoiceRecorder
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.security.Identity
import com.illusion.messenger.theme.IllusionMaterialTheme
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.theme.IllusionTheme
import com.illusion.messenger.theme.bubbleOutBrush
import com.illusion.messenger.voice.VoiceTranscriber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

val STANDARD_EMOJI: List<String> = "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👿 👻 💀 👽 🤖 🎃 😺 😸 😹 😻 😼 😽 🙀 😿 😾 👋 🤚 ✋ 👌 🤌 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 👍 👎 ✊ 👊 👏 🙌 🙏 💪 ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 💕 💯 🔥 ✨ ⭐ 🌈 ☀️ 🌙 ⚡ 🎉 🎁 🎈 🍕 🍔 🍟 ☕ 🍺 🍷 🐶 🐱 🦊 🐻 🐼 🐸 🦄 🌹 🌸 🍀 🚀 💎 🎵 📷 💡 ✅ ❌ ❓".split(" ").filter { it.isNotBlank() }

val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")

/** Форма пузыря сообщения: обычный скруглённый прямоугольник плюс, если showTail=true,
 *  маленький заострённый «хвостик» у внешнего нижнего угла — настоящий, а не просто
 *  уменьшенный радиус скругления (как в iMessage/Telegram). */
private fun tailedBubbleShape(density: Density, outgoing: Boolean, topCorner: Dp, tailCorner: Dp, showTail: Boolean): Shape {
    val otherCorner = 18.dp
    val tailSizeDp = 6.dp
    return GenericShape { size, _ ->
        val topPx = with(density) { topCorner.toPx() }
        val otherPx = with(density) { otherCorner.toPx() }
        val tailCornerPx = with(density) { tailCorner.toPx() }
        val tailPx = with(density) { tailSizeDp.toPx() }
        val tl = if (outgoing) otherPx else topPx
        val tr = if (outgoing) topPx else otherPx
        val br = if (outgoing) tailCornerPx else otherPx
        val bl = if (outgoing) otherPx else tailCornerPx
        addRoundRect(RoundRect(0f, 0f, size.width, size.height,
            CornerRadius(tl), CornerRadius(tr), CornerRadius(br), CornerRadius(bl)))
        if (showTail) {
            if (outgoing) {
                moveTo(size.width - tailPx - 1f, size.height - 0.5f)
                lineTo(size.width + tailPx * 0.7f, size.height + tailPx * 0.55f)
                lineTo(size.width - 0.5f, size.height - tailPx - 1f)
                close()
            } else {
                moveTo(tailPx + 1f, size.height - 0.5f)
                lineTo(-tailPx * 0.7f, size.height + tailPx * 0.55f)
                lineTo(0.5f, size.height - tailPx - 1f)
                close()
            }
        }
    }
}

/** Пульсирующий серый плейсхолдер — пока тяжёлое медиа (фото/видео) ещё декодируется. */
@Composable
fun ShimmerBox(modifier: Modifier) {
    val t = LocalAppTheme.current
    val alpha by rememberInfiniteTransition(label = "shimmer").animateFloat(
        0.35f, 0.65f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "shimmer_a")
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color(t.secondary).copy(alpha = alpha)))
}

val TIMER_OPTIONS = listOf(0 to "timer_off", 10 to "t_10s", 30 to "t_30s", 300 to "t_5m", 3600 to "t_1h", 86400 to "t_1d", 604800 to "t_1w")
// Таймеры, доступные при отправке файла (отдельно от общих таймеров сообщений выше) —
// "выключено" отправляет обычный файл без исчезновения; 3/5/10 секунд делают его исчезающим.
val FILE_TIMER_OPTIONS = listOf(0 to "timer_off", 3 to "t_3s", 5 to "t_5s", 10 to "t_10s")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(nav: Nav, peerId: String) {
    // Своя тема чата (Оформление чата) действует только внутри этого экрана
    IllusionMaterialTheme(IllusionApp.instance.themes.themeFor(peerId)) { ChatScreenBody(nav, peerId) }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ChatScreenBody(nav: Nav, peerId: String) {
    val app = IllusionApp.instance
    val store = app.store
    val node = app.node
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    val group = store.group(peerId)
    val isGroup = store.isGroup(peerId)
    val peer = if (isGroup) null else store.peer(peerId)
    val peerName = group?.name ?: peer?.name ?: "?"
    val calls = app.calls
    var chatMenu by remember { mutableStateOf(false) }
    var pendingVideoCall by remember { mutableStateOf(false) }
    /** Имя автора сообщения (для цитат и групп). */
    val nameOf: (ChatMessage) -> String = { mm ->
        if (mm.outgoing) s["you"] else if (isGroup) store.peer(mm.sender ?: "")?.name ?: "?" else peerName
    }
    val allMsgs = store.messages.filter { it.peerId == peerId }
    val online = store.online[peerId] == true
    val keyWarning = store.keyWarnings[peerId]

    var text by remember { mutableStateOf(TextFieldValue("")) }
    // Поиск эмодзи через «:» — активен, пока после последнего «:» до курсора нет пробела/переноса.
    // first — позиция самого «:» в тексте (куда вставлять выбранный эмодзи), second — то, что набрано после него.
    val emojiTrigger: Pair<Int, String>? = run {
        val cursor = text.selection.end.coerceIn(0, text.text.length)
        val uptoCursor = text.text.substring(0, cursor)
        val lastColon = uptoCursor.lastIndexOf(':')
        if (lastColon == -1) return@run null
        val after = uptoCursor.substring(lastColon + 1)
        if (after.contains(' ') || after.contains('\n') || after.length > 24) null else lastColon to after
    }
    fun insertEmojiToken(replacement: String) {
        val colonIdx = emojiTrigger?.first ?: return
        val cursor = text.selection.end.coerceIn(0, text.text.length)
        val newText = text.text.substring(0, colonIdx) + replacement + text.text.substring(cursor)
        text = TextFieldValue(newText, TextRange(colonIdx + replacement.length))
    }
    var panel by remember { mutableStateOf(false) }
    var panelTab by remember { mutableIntStateOf(0) }
    var showInfo by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var showChatSound by remember { mutableStateOf(false) }
    var showMute by remember { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<ChatMessage?>(null) }
    var menuRow by remember { mutableStateOf(Rect.Zero) }
    // Выделение нескольких сообщений
    val selected = remember(peerId) { mutableStateListOf<String>() }
    var forwardList by remember { mutableStateOf<List<ChatMessage>?>(null) }
    var deleteMany by remember { mutableStateOf(false) }
    // Закреплённые
    var pinIndex by remember(peerId) { mutableIntStateOf(Int.MAX_VALUE) }      // какое закреплённое показано (по умолчанию — последнее)
    var showPinList by remember { mutableStateOf(false) }
    var unpinAllAsk by remember { mutableStateOf(false) }
    var highlightId by remember { mutableStateOf<String?>(null) }
    var menuBubble by remember { mutableStateOf(Rect.Zero) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var searchMode by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var viewer by remember { mutableStateOf<File?>(null) }
    // Признак, что открытое сейчас в viewer фото — исчезающее: тогда просмотр открывается с запретом скриншота.
    var viewerSecure by remember { mutableStateOf(false) }
    // Если фото открыто из альбома — все фото альбома для листания свайпом и индекс открытого.
    var viewerList by remember { mutableStateOf<List<File>>(emptyList()) }
    var viewerStart by remember { mutableStateOf(0) }
    val recorder = remember { VoiceRecorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var recStart by remember { mutableLongStateOf(0L) }
    var recElapsed by remember { mutableLongStateOf(0L) }
    // Путь, а не File: так он переживает пересоздание экрана, пока открыта камера
    var pendingVideoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var lastTypingSent by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()

    val selMsgs = allMsgs.filter { it.id in selected }
    val selecting = selMsgs.isNotEmpty()
    BackHandler(enabled = selecting) { selected.clear() }
    /** Автор оригинала — для «Переслано от …». */
    val authorOf: (ChatMessage) -> String = { mm ->
        if (mm.outgoing) store.myName else if (isGroup) store.peer(mm.sender ?: "")?.name ?: "?" else peerName
    }
    val pinned = store.pinnedOf(peerId)
    /** Прокрутить к сообщению и коротко подсветить его. */
    fun jumpTo(id: String) {
        if (searchMode) { searchMode = false; query = "" }
        val idx = allMsgs.asReversed().indexOfFirst { it.id == id }
        if (idx < 0) { toast(ctx, s["message_deleted"]); return }
        scope.launch {
            listState.animateScrollToItem(idx)
            highlightId = id; delay(1400); if (highlightId == id) highlightId = null
        }
    }
    val searchMatches = remember(allMsgs, query, searchMode) {
        if (searchMode && query.isNotBlank()) {
            allMsgs.asReversed().filter { it.text.contains(query, true) || (it.fileName?.contains(query, true) == true) }
        } else emptyList()
    }
    var matchIdx by remember { mutableIntStateOf(0) }
    val msgs = allMsgs
    LaunchedEffect(searchMode, query) {
        matchIdx = 0
        if (searchMode && searchMatches.isNotEmpty()) {
            val id = searchMatches[0].id
            val idx = allMsgs.asReversed().indexOfFirst { it.id == id }
            if (idx >= 0) {
                listState.animateScrollToItem(idx)
                highlightId = id
            }
        } else if (!searchMode) {
            highlightId = null
        }
    }
    fun jumpMatch(delta: Int) {
        if (searchMatches.isEmpty()) return
        matchIdx = ((matchIdx + delta) % searchMatches.size + searchMatches.size) % searchMatches.size
        val id = searchMatches[matchIdx].id
        val idx = allMsgs.asReversed().indexOfFirst { it.id == id }
        if (idx >= 0) {
            scope.launch {
                listState.animateScrollToItem(idx)
                highlightId = id
                delay(1400)
                if (highlightId == id) highlightId = null
            }
        }
    }
    val lastTyping = store.typing[peerId] ?: 0L
    var isTyping by remember(peerId) { mutableStateOf(false) }
    LaunchedEffect(lastTyping) {
        val rem = lastTyping + 5000L - System.currentTimeMillis()
        if (rem > 0L) {
            isTyping = true
            delay(rem)
        }
        isTyping = false
    }

    DisposableEffect(peerId) {
        store.activeChat = peerId
        onDispose { store.activeChat = null; recorder.cancel(); AudioPlayer.stop(); node.stopActivity(peerId) }
    }
    var prevMsgCount by remember(peerId) { mutableIntStateOf(allMsgs.size) }
    LaunchedEffect(allMsgs.size, store.appForeground) {
        if (store.appForeground) {
            store.clearUnread(peerId)
            Notifier.cancel(ctx, peerId)
            node.markRead(peerId, allMsgs.filter { !it.outgoing && it.status < MsgStatus.READ }.map { it.id })
        }
        if (allMsgs.size > prevMsgCount && !searchMode) {
            listState.animateScrollToItem(0)
        }
        prevMsgCount = allMsgs.size
    }
    // «Выбирает смайлик…» / «выбирает стикер…» — пока открыта панель (вкладка «Стикеры» — стикер)
    LaunchedEffect(panel, panelTab, recording) {
        while (panel && !recording) {
            node.activity(peerId, if (panelTab == 2) "sticker" else "emoji")
            delay(3000)
        }
    }
    // «Записывает голосовое…» — пока идёт запись (удержание или закреплённая)
    LaunchedEffect(recording) {
        if (recording) node.startActivity(peerId, "voice", 30 * 60_000L) else node.stopActivity(peerId)
    }
    LaunchedEffect(text.text) {
        val n = System.currentTimeMillis()
        if (text.text.isNotBlank() && editing == null && n - lastTypingSent > 3000) { lastTypingSent = n; node.typing(peerId) }
    }
    LaunchedEffect(recording) { while (recording) { recElapsed = System.currentTimeMillis() - recStart; delay(200) } }

    val callPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.RECORD_AUDIO] != true) { toast(ctx, s["mic_permission"]); return@rememberLauncherForActivityResult }
        val withVideo = pendingVideoCall && res[Manifest.permission.CAMERA] == true
        calls.startCall(peerId, withVideo) { toast(ctx, s[it]) }
    }
    fun call(video: Boolean) {
        pendingVideoCall = video
        val need = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (video) need += Manifest.permission.CAMERA
        callPermissions.launch(need.toTypedArray())
    }

    /** Забрать id ответа и сбросить панель ответа. */
    fun takeReply(): String? { val r = replyTo?.id; replyTo = null; return r }

    fun sendFile(f: File, kind: MsgKind, ext: String) {
        if (f.length() > P2PNode.MAX_MEDIA) { toast(ctx, s["file_too_large"]); f.delete(); return }
        val name = store.saveMedia(f.readBytes(), ext)
        f.delete()
        node.send(peerId, kind, "", name, replyTo = takeReply())
    }

    // ---------- Голосовое: удерживайте кнопку, свайп вверх — закрепить, влево — отменить ----------
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val recLockPx = with(density) { 80.dp.toPx() }
    val recCancelPx = with(density) { 120.dp.toPx() }
    var recHolding by remember { mutableStateOf(false) }
    var recLocked by remember { mutableStateOf(false) }
    var recDragX by remember { mutableFloatStateOf(0f) }
    var recDragY by remember { mutableFloatStateOf(0f) }
    var micCenter by remember { mutableStateOf(Offset.Zero) }

    fun cancelRecording() {
        recorder.cancel(); recording = false; recLocked = false; recHolding = false
    }
    fun stopAndSendRecording() {
        val elapsed = System.currentTimeMillis() - recStart
        val f = recorder.stop()
        recording = false; recLocked = false; recHolding = false
        if (f != null) { if (elapsed > 700) sendFile(f, MsgKind.VOICE, "m4a") else f.delete() }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        toast(ctx, if (granted) s["voice_hold"] else s["mic_permission"])
    }
    val micGesture = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
                waitForUpOrCancellation()
                return@awaitEachGesture
            }
            AudioPlayer.stop()
            if (!recorder.start()) { toast(ctx, s["mic_permission"]); waitForUpOrCancellation(); return@awaitEachGesture }
            recStart = System.currentTimeMillis(); recElapsed = 0; recording = true
            recHolding = true; recLocked = false; recDragX = 0f; recDragY = 0f
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            var outcome = 0                       // 0 — отпустили, 1 — отмена, 2 — закрепили
            try {
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    val d = ch.position - down.position
                    recDragX = d.x.coerceAtMost(0f)
                    recDragY = d.y.coerceAtMost(0f)
                    ch.consume()                  // свайп назад и список сообщений этот жест не получат
                    if (-recDragY > recLockPx) { outcome = 2; break }
                    if (-recDragX > recCancelPx) { outcome = 1; break }
                }
            } catch (e: CancellationException) {
                outcome = 1; throw e
            } finally {
                recDragX = 0f; recDragY = 0f; recHolding = false
                when (outcome) {
                    2 -> { recLocked = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                    1 -> cancelRecording()
                    else -> if (System.currentTimeMillis() - recStart < 400) {
                        cancelRecording(); toast(ctx, s["voice_hold"])     // просто нажали — подсказываем
                    } else stopAndSendRecording()
                }
            }
        }
    }


    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val f = pendingVideoPath?.let { File(it) }
        pendingVideoPath = null
        node.stopActivity(peerId)
        if (r.resultCode == Activity.RESULT_OK && f != null && f.exists() && f.length() > 0) {
            val reply = takeReply()
            scope.launch {
                if (f.length() > P2PNode.MAX_MEDIA) { f.delete(); toast(ctx, s["file_too_large"]); return@launch }
                val name = withContext(Dispatchers.IO) { runCatching { store.saveMedia(f.readBytes(), "mp4") }.getOrNull().also { f.delete() } }
                if (name != null) node.send(peerId, MsgKind.VIDEO, "", name, replyTo = reply) else toast(ctx, s["camera_failed"])
            }
        } else f?.delete()
    }
    fun launchVideoCamera() {
        try {
            val dir = File(ctx.cacheDir, "capture").apply { mkdirs() }
            val f = File(dir, "video_${System.currentTimeMillis()}.mp4")
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, uri)
                putExtra(MediaStore.EXTRA_DURATION_LIMIT, 60)
                putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 0)
                putExtra("android.intent.extras.CAMERA_FACING", 1)
                putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingVideoPath = f.absolutePath
            node.startActivity(peerId, "video", 75_000L)      // «записывает видеосообщение…», пока открыта камера
            videoLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            pendingVideoPath = null; node.stopActivity(peerId); toast(ctx, s["no_camera_app"])
        } catch (e: Exception) {
            // SecurityException и прочее: не роняем приложение, а показываем причину
            pendingVideoPath = null; node.stopActivity(peerId); toast(ctx, s["camera_failed"] + ": " + (e.message ?: e.javaClass.simpleName))
        }
    }

    /**
     * Android запрещает открывать системную камеру приложению, которое объявило разрешение CAMERA
     * (оно нужно нам для видеозвонков), но ещё не получило его — иначе SecurityException и вылет.
     * Поэтому сначала спрашиваем камеру (и микрофон — для звука в видео).
     */
    val videoPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val hasCamera = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasCamera) launchVideoCamera() else toast(ctx, s["camera_permission"])
    }
    fun recordVideo() {
        AudioPlayer.stop()
        val need = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            .filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) launchVideoCamera() else videoPermissions.launch(need.toTypedArray())
    }

    fun sendPhotoUri(uri: android.net.Uri) {
        val reply = takeReply()
        scope.launch {
            val name = withContext(Dispatchers.IO) { Images.compressPhoto(ctx, uri)?.let { store.saveMedia(it, "jpg") } }
            if (name == null) toast(ctx, s["photo_failed"]) else node.send(peerId, MsgKind.PHOTO, "", name, replyTo = reply)
        }
    }

    // Одно или несколько фото: сначала сжимаются во временные файлы и показываются в одном
    // предпросмотре-слайд-шоу с подписью, и только по кнопке «Отправить» уходят все сразу.
    var pendingPhotos by remember { mutableStateOf<List<File>>(emptyList()) }
    var stagingPhotos by remember { mutableStateOf(false) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isEmpty() || stagingPhotos || pendingPhotos.isNotEmpty()) return@rememberLauncherForActivityResult
        stagingPhotos = true
        scope.launch {
            val staged = withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "outgoing_photos").apply { mkdirs() }
                uris.mapIndexedNotNull { i, uri ->
                    Images.compressPhoto(ctx, uri)?.let { b ->
                        runCatching { File(dir, "${System.currentTimeMillis()}_$i.jpg").also { it.writeBytes(b) } }.getOrNull()
                    }
                }
            }
            stagingPhotos = false
            if (staged.size < uris.size) toast(ctx, s["photo_failed"])
            if (staged.isNotEmpty()) pendingPhotos = staged
        }
    }
    if (pendingPhotos.isNotEmpty()) {
        val batch = pendingPhotos
        SendPhotosDialog(batch,
            onSend = { caption ->
                pendingPhotos = emptyList()
                val reply = takeReply()
                scope.launch {
                    batch.forEachIndexed { i, f ->
                        val name = withContext(Dispatchers.IO) {
                            runCatching { store.saveMedia(f.readBytes(), "jpg") }.getOrNull().also { f.delete() }
                        }
                        if (name == null) toast(ctx, s["photo_failed"])
                        else node.send(peerId, MsgKind.PHOTO, if (i == 0) caption else "", name, replyTo = if (i == 0) reply else null)
                    }
                }
            },
            onCancel = { batch.forEach { it.delete() }; pendingPhotos = emptyList() })
    }
    // Выбранные файлы (один или сразу несколько) копируются во временную папку и показываются
    // в ОДНОМ общем диалоге — отправляются все вместе одной пачкой по одной кнопке, с одним общим
    // таймером исчезновения, а не по отдельному диалогу на каждый файл.
    var pendingFiles by remember { mutableStateOf<List<Pair<File, String>>>(emptyList()) }
    var stagingFiles by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty() || stagingFiles || pendingFiles.isNotEmpty()) return@rememberLauncherForActivityResult
        stagingFiles = true
        scope.launch {
            var tooLarge = 0
            val staged = withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "outgoing").apply { mkdirs() }
                uris.mapIndexedNotNull { i, uri ->
                    val display = (Images.displayName(ctx, uri) ?: "file").replace('/', '_').replace('\\', '_').take(120)
                    val bytes = Images.readLimited(ctx, uri, P2PNode.MAX_MEDIA)
                    if (bytes == null) { tooLarge++; null }
                    else File(dir, "${System.currentTimeMillis()}_${i}_" + display.takeLast(60)).also { it.writeBytes(bytes) } to display
                }
            }
            stagingFiles = false
            if (tooLarge > 0) toast(ctx, s["file_too_large"])
            pendingFiles = staged
        }
    }
    if (pendingFiles.isNotEmpty()) {
        val batch = pendingFiles
        SendFilesDialog(batch, initialTtlSec = group?.disappearSec ?: peer?.disappearSec ?: 0,
            onSend = { ttlSec ->
                pendingFiles = emptyList()
                val reply = takeReply()
                scope.launch {
                    // Отправляем всю пачку подряд, в том порядке, в котором файлы были выбраны;
                    // ответ (reply) прикрепляется только к первому файлу пачки.
                    batch.forEachIndexed { i, (f, display) ->
                        val name = withContext(Dispatchers.IO) {
                            runCatching { store.saveMedia(f.readBytes(), display.substringAfterLast('.', "bin")) }.getOrNull().also { f.delete() }
                        }
                        if (name == null) toast(ctx, s["file_too_large"])
                        else node.send(peerId, MsgKind.FILE, "", name, fileName = display,
                            replyTo = if (i == 0) reply else null, ttlOverride = ttlSec)
                    }
                }
            },
            onCancel = { batch.forEach { it.first.delete() }; pendingFiles = emptyList() })
    }

    fun insert(str: String) {
        val sel = text.selection
        val start = sel.min.coerceIn(0, text.text.length)
        val end = sel.max.coerceIn(start, text.text.length)
        val nt = text.text.replaceRange(start, end, str)
        text = TextFieldValue(nt, TextRange((start + str.length).coerceIn(0, nt.length)))
    }

    fun sendText() {
        val body = text.text.trim()
        if (body.isEmpty()) return
        val e = editing
        if (e != null) { node.edit(peerId, e.id, body); editing = null }
        else {
            node.send(peerId, MsgKind.TEXT, body, replyTo = takeReply())
            // Отправленные эмодзи (обычные и свои «:code:») автоматически попадают в «Избранное»,
            // поверх всех остальных — без необходимости долгого нажатия.
            P2PNode.EMOJI_RE.findAll(body).forEach { store.addFavoriteEmoji(it.value) }
            STANDARD_EMOJI.forEach { if (body.contains(it)) store.addFavoriteEmoji(it) }
        }
        text = TextFieldValue("")
    }

    var boxOrigin by remember { mutableStateOf(Offset.Zero) }
    val chatGlassAlpha = if (t.dark) 0.72f else 0.78f
    var topChromePx by remember { mutableIntStateOf(0) }
    var bottomChromePx by remember { mutableIntStateOf(0) }
    val topInset = with(density) { topChromePx.toDp() }
    val bottomInset = with(density) { bottomChromePx.toDp() }

    Box(Modifier.fillMaxSize().background(Color(t.chatBg)).onGloballyPositioned { boxOrigin = it.boundsInRoot().topLeft }) {
        val menuBlur by animateDpAsState(if (menuFor != null) 14.dp else 0.dp, label = "menuBlur")
        val rev = remember(msgs) { msgs.asReversed() }
        // Фото-альбомы: несколько фото, отправленных одной пачкой, показываются одной сеткой.
        // Первое (самое раннее) фото — «голова» альбома, остальные в ленте скрыты.
        val albumInfo = remember(msgs) { computePhotoAlbums(msgs) }
        val albumHeads = albumInfo.first
        val albumHidden = albumInfo.second
        val floatingDate by remember(rev, s) {
            derivedStateOf {
                val topIdx = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf null
                val ts = rev.getOrNull(topIdx)?.ts ?: return@derivedStateOf null
                val nowCal = Calendar.getInstance()
                val msgCal = Calendar.getInstance().apply { timeInMillis = ts }
                val yestCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                when {
                    nowCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
                        nowCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR) -> s["today"]
                    yestCal.get(Calendar.YEAR) == msgCal.get(Calendar.YEAR) &&
                        yestCal.get(Calendar.DAY_OF_YEAR) == msgCal.get(Calendar.DAY_OF_YEAR) -> s["yesterday"]
                    else -> SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(ts))
                }
            }
        }
        Box(Modifier.fillMaxSize().then(if (menuBlur > 0.dp) Modifier.blur(menuBlur) else Modifier)) {
            // 1. Фон и лента сообщений
            Box(Modifier.fillMaxSize()) {
                val wp = app.themes.wallpaperFor(peerId)
                if (wp != null) {
                    val img = remember(wp.absolutePath) { Images.load(wp, 1920) }
                    // Эффект параллакса: обои сдвигаются медленнее самого списка сообщений, создавая ощущение глубины,
                    // плюс лёгкий масштаб, чтобы при сдвиге не было видно края картинки.
                    // Цель пересчитывается на каждый кадр скролла, а сама картинка плавно "догоняет" её мягкой пружиной,
                    // без рывков и скачков при быстрой прокрутке.
                    // Максимально плавная версия: пружина сильно "смягчена" (StiffnessVeryLow — картинка
                    // медленно и мягко "дотекает" до цели, без малейшего ощущения резкости), а лёгкое
                    // дыхание масштаба добавляет объём без рывков.
                    val parallaxTarget = listState.firstVisibleItemScrollOffset * 0.08f + listState.firstVisibleItemIndex * 2.5f
                    val parallaxY by animateFloatAsState(
                        targetValue = parallaxTarget.coerceIn(-80f, 80f),
                        animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessVeryLow),
                        label = "chatWallpaperParallax"
                    )
                    val parallaxScale by animateFloatAsState(
                        targetValue = 1.06f + (kotlin.math.abs(parallaxY) / 80f) * 0.015f,
                        animationSpec = spring(dampingRatio = 1f, stiffness = Spring.StiffnessVeryLow),
                        label = "chatWallpaperParallaxScale"
                    )
                    if (img != null) Image(img, null,
                        Modifier.fillMaxSize().graphicsLayer { translationY = parallaxY; scaleX = parallaxScale; scaleY = parallaxScale },
                        contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = app.themes.dimFor(peerId))))
                }

                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(
                        start = 8.dp, end = 8.dp,
                        top = topInset + 6.dp, bottom = bottomInset + 6.dp
                    )
                ) {
                    itemsIndexed(rev.distinctBy { it.id }, key = { _, m -> m.id }) { idx, m ->
                        if (m.id in albumHidden) { Spacer(Modifier.height(0.dp)); return@itemsIndexed }
                        val albumIds = albumHeads[m.id]?.map { it.id } ?: listOf(m.id)
                        val isSel = m.id in selected
                        val hl by animateFloatAsState(if (highlightId == m.id) 1f else 0f, tween(450), label = "hl")
                        val older = rev.getOrNull(idx + 1)
                        val newer = run {
                            var j = idx - 1
                            while (j >= 0 && rev[j].id in albumHidden) j--
                            rev.getOrNull(j)
                        }
                        val sameSender: (ChatMessage?) -> Boolean = { other ->
                            other != null &&
                                m.kind != MsgKind.CALL && other.kind != MsgKind.CALL &&
                                m.outgoing == other.outgoing &&
                                (m.outgoing || m.sender == other.sender) &&
                                abs(m.ts - other.ts) <= 120_000L
                        }
                        val groupedAbove = sameSender(older)
                        val groupedBelow = sameSender(newer)
                        // Плавное появление новых сообщений и мягкое "доезжание" на новую позицию
                        // при перестановке/удалении — вместо мгновенного скачка на место.
                        Row(Modifier.fillMaxWidth()
                            .animateItem(
                                fadeInSpec = tween(220, easing = FastOutSlowInEasing),
                                placementSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                                fadeOutSpec = tween(150)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSel) Color(t.accent).copy(alpha = 0.16f) else Color(t.accent).copy(alpha = 0.22f * hl)),
                            verticalAlignment = Alignment.CenterVertically) {
                            SelectCheck(visible = selecting, checked = isSel)
                            Box(Modifier.weight(1f)) {
                                // У фото, файлов и видео-кружков одно касание уже занято просмотром/проигрыванием — долгое нажатие
                                // у них открывает стеклянное меню (там и реакции, и «Выбрать»). У остальных типов короткое
                                // нажатие само открывает меню, поэтому долгое нажатие там удобнее оставить быстрым выбором.
                                val quickSelect = m.kind !in setOf(MsgKind.PHOTO, MsgKind.FILE, MsgKind.VIDEO)
                                SwipeToReply(enabled = !selecting && m.kind != MsgKind.CALL && group?.left != true,
                                    onReply = { replyTo = m; editing = null; if (!panel) keyboard?.show() }) {
                                    MessageBubble(m, nameOf, showSender = isGroup,
                                        groupedAbove = groupedAbove, groupedBelow = groupedBelow,
                                        album = albumHeads[m.id],
                                        onMenu = { row, bubble -> menuRow = row; menuBubble = bubble; menuFor = m },
                                        onOpenPhoto = { f, sec ->
                                            val files = albumHeads[m.id]?.mapNotNull { pm -> pm.file?.let { store.media(it) } } ?: emptyList()
                                            viewerList = files
                                            viewerStart = files.indexOfFirst { it.absolutePath == f.absolutePath }.coerceAtLeast(0)
                                            viewer = f; viewerSecure = sec
                                        },
                                        onLongPress = if (quickSelect) ({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); if (!isSel) selected.addAll(albumIds.filter { it !in selected }) }) else null,
                                        onJumpToReply = { id -> jumpTo(id) })
                                }
                                // В режиме выделения любое нажатие по строке — отметить / снять отметку
                                if (selecting) Box(Modifier.matchParentSize().pointerInput(m.id) {
                                    detectTapGestures(onTap = { if (m.id in selected) selected.removeAll(albumIds) else selected.addAll(albumIds.filter { it !in selected }) })
                                })
                            }
                        }
                    }
                }
            }

            // Плавающая дата
            androidx.compose.animation.AnimatedVisibility(
                visible = listState.isScrollInProgress && floatingDate != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topInset + 8.dp)
            ) {
                GlassSurface(null, CircleShape, blur = 18.dp, tintAlpha = chatGlassAlpha) {
                    Text(
                        floatingDate.orEmpty(),
                        color = Color(t.text),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            // Коллапс шапки: при прокрутке вверх по истории аватар и заголовок
            // чуть "сжимаются", у самого верха (последнее сообщение) разворачиваются обратно.
            val collapseT by animateFloatAsState(
                targetValue = if (listState.firstVisibleItemIndex > 0) 1f
                    else (listState.firstVisibleItemScrollOffset / 260f).coerceIn(0f, 1f),
                animationSpec = spring(stiffness = Spring.StiffnessMedium), label = "headerCollapse"
            )

            // 2. Плавающий стеклянный верх чата (шапка + закреплённое сообщение)
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { topChromePx = it.height }
            ) {
                if (selecting) SelectionTopBar(
                    count = selMsgs.size,
                    canReply = selMsgs.size == 1 && group?.left != true && selMsgs[0].kind != MsgKind.CALL,
                    canCopy = selMsgs.all { it.kind == MsgKind.TEXT },
                    glass = null,
                    glassLook = true,
                    onClose = { selected.clear() },
                    onReply = { replyTo = selMsgs[0]; editing = null; selected.clear(); keyboard?.show() },
                    onCopy = {
                        val txt = if (selMsgs.size == 1) selMsgs[0].text
                                  else selMsgs.sortedBy { it.ts }.joinToString("\n\n") { "[" + formatTime(it.ts) + "] " + authorOf(it) + ": " + it.text }
                        copyToClipboard(ctx, txt); toast(ctx, s["copied"]); selected.clear()
                    }
                ) else TgTopBar(
                    title = peerName + if (peer?.verified == true) " ✔" else "",
                    titleBadge = { NameBadge(peerId, 22.dp) },
                    subtitle = when {
                        isTyping -> activityText(peerId, isGroup, s)
                        isGroup -> s["members_count"] + ": " + (group?.members?.size ?: 0)
                        online -> s["online"]
                        else -> s["offline"]
                    } + (if ((group?.disappearSec ?: peer?.disappearSec ?: 0) > 0) "  ⏱" else "") +
                        (if (Notifier.isMuted(peerId)) "  🔕" else ""),
                    onBack = { nav.back() },
                    onTitleClick = { if (isGroup) nav.go(Screen.GroupInfo(peerId)) else nav.go(Screen.UserProfile(peerId)) },
                    subtitleContent = if (isTyping) ({
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ActivityLine(peerId, isGroup, s, Color(t.accent), 13.sp, Modifier.weight(1f, fill = false))
                            if ((group?.disappearSec ?: peer?.disappearSec ?: 0) > 0) Text("  ⏱", color = Color(t.secondary), fontSize = 13.sp)
                            if (Notifier.isMuted(peerId)) Text("  🔕", color = Color(t.secondary), fontSize = 13.sp)
                        }
                    }) else null,
                    titleContent = {
                        Text(peerName + if (peer?.verified == true) " \u2714" else "", color = Color(t.text),
                            fontSize = (19f - collapseT * 3f).sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    },
                    leading = {
                        // Упрощённый аналог shared-element перехода: аватар "вырастает" из
                        // небольшого масштаба с проявлением при первом появлении экрана чата.
                        val enter = remember(peerId) { Animatable(0.4f) }
                        LaunchedEffect(peerId) { enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)) }
                        Box(Modifier.graphicsLayer {
                            val s = enter.value * (1f - collapseT * 0.22f)
                            scaleX = s; scaleY = s; alpha = enter.value.coerceIn(0f, 1f)
                        }
                            .clickable { if (isGroup) nav.go(Screen.GroupInfo(peerId)) else nav.go(Screen.UserProfile(peerId)) }) {
                            Avatar(peerName, peerId, 38.dp)
                        }
                    },
                    searchActive = searchMode,
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    onSearchClose = { searchMode = false; query = ""; highlightId = null },
                    searchPlaceholder = s["search_in_chat"],
                    searchTrailing = {
                        if (query.isNotBlank()) {
                            Text(
                                text = if (searchMatches.isEmpty()) "0/0" else "${matchIdx + 1}/${searchMatches.size}",
                                color = Color(t.secondary),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                            IconButton(onClick = { jumpMatch(1) }, enabled = searchMatches.isNotEmpty()) {
                                Icon(Icons.Filled.KeyboardArrowUp, null, tint = Color(t.text).copy(alpha = if (searchMatches.isNotEmpty()) 1f else 0.35f))
                            }
                            IconButton(onClick = { jumpMatch(-1) }, enabled = searchMatches.isNotEmpty()) {
                                Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color(t.text).copy(alpha = if (searchMatches.isNotEmpty()) 1f else 0.35f))
                            }
                        } else {
                            Spacer(Modifier.width(8.dp))
                        }
                    },
                    glass = null,
                    glassLook = true,
                    actions = {
                        if (keyWarning != null) IconButton(onClick = { showInfo = true }) {
                            Icon(Ic.Warning, null, tint = Color(0xFFFFC107))
                        }
                        if (!isGroup) IconButton(onClick = { call(false) }) { Icon(Ic.Call, s["audio_call"], tint = Color(t.text)) }
                        Box {
                            IconButton(onClick = { chatMenu = true }) { Icon(Ic.MoreVert, null, tint = Color(t.text)) }
                            DropdownMenu(expanded = chatMenu, onDismissRequest = { chatMenu = false }) {
                                if (!isGroup) DropdownMenuItem(text = { Text(s["video_call"]) }, leadingIcon = { Icon(Ic.Videocam, null) },
                                    onClick = { chatMenu = false; call(true) })
                                DropdownMenuItem(text = { Text(s["search_in_chat"]) }, leadingIcon = { Icon(Ic.Search, null) },
                                    onClick = { chatMenu = false; searchMode = true; query = "" })
                                DropdownMenuItem(text = { Text(s["disappearing"]) }, leadingIcon = { Icon(Ic.Timer, null) },
                                    onClick = { chatMenu = false; showTimer = true })
                                DropdownMenuItem(text = { Text(s["chat_look"]) }, leadingIcon = { Icon(Ic.Palette, null) },
                                    onClick = { chatMenu = false; nav.go(Screen.ChatLook(peerId)) })
                                val mutedNow = Notifier.isMuted(peerId)
                                DropdownMenuItem(text = { Text(if (mutedNow) s["unmute"] else s["mute_title"]) },
                                    leadingIcon = { Icon(if (mutedNow) Ic.Notifications else Ic.NotificationsOff, null) },
                                    onClick = {
                                        chatMenu = false
                                        if (mutedNow) { Notifier.unmute(ctx, peerId); toast(ctx, s["unmute_done"]) } else showMute = true
                                    })
                                DropdownMenuItem(text = { Text(s["chat_sound"]) }, leadingIcon = { Icon(Ic.MusicNote, null) },
                                    onClick = { chatMenu = false; showChatSound = true })
                                if (!isGroup) DropdownMenuItem(text = { Text(s["view_profile"]) }, leadingIcon = { Icon(Ic.AccountCircle, null) },
                                    onClick = { chatMenu = false; nav.go(Screen.UserProfile(peerId)) })
                                if (isGroup) DropdownMenuItem(text = { Text(s["group_info"]) }, leadingIcon = { Icon(Ic.Group, null) },
                                    onClick = { chatMenu = false; nav.go(Screen.GroupInfo(peerId)) })
                                else DropdownMenuItem(text = { Text(s["safety_code"]) }, leadingIcon = { Icon(Ic.Lock, null) },
                                    onClick = { chatMenu = false; showInfo = true })
                            }
                        }
                    }
                )
                // Панель закреплённого сообщения выезжает сверху с лёгким отскоком, а не появляется мгновенно.
                androidx.compose.animation.AnimatedVisibility(
                    visible = pinned.isNotEmpty() && !searchMode,
                    enter = fadeIn(tween(200)) + slideInVertically(
                        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)
                    ) { -it },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { -it }
                ) {
                    // Защита: во время анимации исчезновения pinned уже может стать пустым.
                    if (pinned.isNotEmpty()) {
                    val shown = pinIndex.coerceIn(0, pinned.lastIndex.coerceAtLeast(0))
                    PinnedBar(pinned, shown, preview = { node.preview(it, s) },
                        glass = null,
                        glassLook = true,
                        onClick = {
                            jumpTo(pinned[shown].id)
                            // следующее нажатие — к предыдущему закреплённому, после самого старого — снова к последнему
                            pinIndex = if (shown == 0) pinned.lastIndex else shown - 1
                        },
                        onList = { showPinList = true },
                        onUnpin = { node.pin(peerId, pinned[shown].id, on = false, forAll = true) })
                    }
                }
                if (keyWarning != null) Surface(color = Color(0xFFB71C1C)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(s["key_changed"], color = Color.White, fontSize = 14.sp)
                        TextButton(onClick = { store.acceptNewKey(peerId); node.reconnect(peerId) }) {
                            Text(s["accept_key"], color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Плавающий стеклянный чат-бар (ответ/правка + подсказки эмодзи + поле ввода + панель стикеров)
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .onSizeChanged { bottomChromePx = it.height }
            ) {
                if (selecting) {
                    SelectionBottomBar(
                        canForward = selMsgs.none { it.kind == MsgKind.CALL },
                        glass = null,
                        onDelete = { deleteMany = true },
                        onForward = { forwardList = selMsgs }
                    )
                } else if (group?.left == true) {
                    GlassSurface(
                        state = null,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        blur = 24.dp,
                        tintAlpha = chatGlassAlpha
                    ) {
                        Text(s["group_left"], color = Color(t.secondary), modifier = Modifier.fillMaxWidth().padding(16.dp))
                    }
                } else {
                    val bar = editing ?: replyTo
                    val hasAttachments = bar != null || emojiTrigger != null
                    GlassSurface(
                        state = null,
                        shape = RoundedCornerShape(if (hasAttachments) 24.dp else 28.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                        blur = 26.dp,
                        tintAlpha = chatGlassAlpha
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            if (bar != null) {
                                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (editing != null) Ic.Edit else Ic.Reply, null, tint = Color(t.accent))
                                    Spacer(Modifier.width(10.dp))
                                    Box(Modifier.width(2.5.dp).height(34.dp).clip(CircleShape).background(Color(t.accent)))
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(if (editing != null) s["editing"] else nameOf(bar),
                                            color = Color(t.accent), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text(node.preview(bar, s), color = Color(t.secondary), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = {
                                        if (editing != null) text = TextFieldValue("")
                                        editing = null; replyTo = null
                                    }) { Icon(Ic.Close, null, tint = Color(t.secondary)) }
                                }
                                Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color(t.text).copy(alpha = 0.08f)))
                            }

                            emojiTrigger?.let { (_, query) ->
                                EmojiSearchRow(query) { pick -> insertEmojiToken(pick) }
                                Box(Modifier.fillMaxWidth().height(0.6.dp).background(Color(t.text).copy(alpha = 0.08f)))
                            }

                            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    // Переключение между строкой записи и обычным полем ввода — плавным
                                    // кросс-фейдом, а не мгновенной подменой содержимого.
                                    // Без Crossfade: во время затухания старое поле ввода оставалось в композиции уже
                                    // отсоединённым, и Compose падал с NPE в LegacyCursorAnchorInfoController.
                                    run { val rec = recording
                                    if (rec) {
                                        // Полоска записи: красная точка, время, подсказка или «Отмена»
                                        val blink by rememberInfiniteTransition(label = "rec").animateFloat(
                                            1f, 0.2f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "dot")
                                        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(10.dp).graphicsLayer { alpha = blink }.clip(CircleShape).background(Color(0xFFE53935)))
                                            Spacer(Modifier.width(8.dp))
                                            Text(formatDuration(recElapsed), color = Color(t.text), fontFamily = FontFamily.Monospace)
                                            Spacer(Modifier.width(12.dp))
                                            if (recLocked) {
                                                Spacer(Modifier.weight(1f))
                                                TextButton(onClick = { cancelRecording() }) { Text(s["cancel"], color = Color(0xFFE53935)) }
                                            } else {
                                                val k = (1f + recDragX / recCancelPx).coerceIn(0f, 1f)
                                                Text("‹ " + s["slide_cancel"], color = Color(t.secondary), fontSize = 14.sp, maxLines = 1,
                                                    modifier = Modifier.weight(1f).graphicsLayer { translationX = recDragX * 0.5f; alpha = k })
                                            }
                                        }
                                    } else Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            panel = !panel
                                            if (panel) keyboard?.hide() else keyboard?.show()
                                        }) {
                                            Icon(if (panel) Ic.Keyboard else Ic.EmojiEmotions, null, tint = Color(t.secondary))
                                        }
                                        val fieldInteraction = remember { MutableInteractionSource() }
                                        // Переключение на панель эмодзи не снимает фокус с поля ввода, поэтому
                                        // onFocusChanged не сработает при повторном тапе на уже сфокусированное
                                        // поле — слушаем сами нажатия через interactionSource, это надёжнее.
                                        LaunchedEffect(fieldInteraction) {
                                            fieldInteraction.interactions.collect { if (it is PressInteraction.Press && panel) { panel = false; keyboard?.show() } }
                                        }
                                        TextField(
                                            value = text,
                                            onValueChange = { text = it },
                                            placeholder = { Text(s["message_hint"], color = Color(t.secondary)) },
                                            maxLines = 5,
                                            // Новое сообщение и каждое предложение — с заглавной буквы
                                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                            interactionSource = fieldInteraction,
                                            modifier = Modifier.weight(1f)
                                                .onFocusChanged { fs ->
                                                    if (fs.isFocused && panel) panel = false
                                                },
                                            colors = TextFieldDefaults.colors(
                                                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                                focusedTextColor = Color(t.text), unfocusedTextColor = Color(t.text),
                                                cursorColor = Color(t.accent)
                                            )
                                        )
                                        if (text.text.isBlank() && editing == null) {
                                            IconButton(onClick = { attachMenu = true }) { Icon(Ic.AttachFile, s["attach"], tint = Color(t.secondary)) }
                                            IconButton(onClick = { recordVideo() }) { Icon(Ic.Videocam, null, tint = Color(t.secondary)) }
                                        }
                                    }
                                    }
                                }
                                // Правая кнопка. Микрофон остаётся тем же элементом всю запись — иначе жест оборвётся
                                val sendActive = !recording && editing == null && text.text.isNotBlank()
                                // Морф иконки: отправка "влетает" с поворотом и масштабом, а не мгновенно
                                // подменяет микрофон — лёгкое ощущение превращения одной кнопки в другую.
                                val morph = remember { Animatable(0f) }
                                LaunchedEffect(sendActive) {
                                    morph.snapTo(0f)
                                    morph.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                                }
                                when {
                                    recLocked -> Box(
                                        Modifier.padding(4.dp).size(42.dp).clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(Color(t.accent), Color(t.primary))))
                                            .clickable { stopAndSendRecording() },
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Ic.Send, s["send"], tint = Color.White, modifier = Modifier.size(20.dp)) }
                                    recording || (text.text.isBlank() && editing == null) -> Box(
                                        Modifier.size(48.dp).onGloballyPositioned { micCenter = it.boundsInRoot().center }.then(micGesture),
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Ic.Mic, s["voice_hold"], tint = if (recording) Color.Transparent else Color(t.secondary),
                                        modifier = Modifier.graphicsLayer {
                                            scaleX = 0.5f + 0.5f * morph.value; scaleY = 0.5f + 0.5f * morph.value
                                            rotationZ = (1f - morph.value) * -25f
                                        }) }
                                    else -> Box(
                                        Modifier.padding(end = 4.dp).size(40.dp).clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(Color(t.accent), Color(t.primary))))
                                            .clickable { haptic.performHapticFeedback(HapticFeedbackType.LongPress); sendText() },
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Ic.Send, s["send"], tint = Color.White, modifier = Modifier.size(20.dp).graphicsLayer {
                                        scaleX = 0.5f + 0.5f * morph.value; scaleY = 0.5f + 0.5f * morph.value
                                        rotationZ = (1f - morph.value) * 25f
                                    }) }
                                }
                            }
                        }
                    }
                }

                // Панель эмодзи/стикеров плавно выезжает снизу с проявлением, а не появляется мгновенно.
                AnimatedVisibility(
                    visible = panel && !selecting,
                    enter = fadeIn(tween(200)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 3 }
                ) {
                EmojiStickerPanel(
                    onTab = { panelTab = it },
                    onEmoji = { insert(it) },
                    onSticker = { file ->
                        val reply = takeReply()
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                val src = store.media(file)
                                if (src.exists()) runCatching {
                                    store.saveMedia(src.readBytes(), file.substringAfterLast('.', "webp"))
                                }.getOrNull() else null
                            }
                            if (saved != null) {
                                node.send(peerId, MsgKind.STICKER, "", saved, replyTo = reply)
                                // Отправленный стикер/GIF (GIF — тот же механизм, анимированный файл в наборе
                                // стикеров) автоматически попадает в «Избранное», как и эмодзи выше.
                                store.addFavoriteSticker(file)
                            }
                        }
                    },
                    onCreateEmoji = { nav.go(Screen.Creator(sticker = false, packId = null)) },
                    onManageStickers = { nav.go(Screen.StickerManager) }
                )
                }
            }

            // Стрелка «в конец чата»: видна, только когда прокрутили вверх от самого
            // свежего сообщения (reverseLayout = true, поэтому «конец» — это индекс 0).
            AnimatedVisibility(
                visible = listState.firstVisibleItemIndex > 0,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = bottomInset + 14.dp)
            ) {
                GlassFab(null, Icons.Filled.KeyboardArrowDown, Modifier.size(42.dp)) {
                    scope.launch { listState.animateScrollToItem(0) }
                }
            }
        }

        // Стеклянное меню сообщения поверх размытого чата
        menuFor?.let { m ->
            val f = m.file
            // Если меню открыто на фото-альбоме — удаление, пересылка и «Выбрать» применяются ко всем его фото.
            val menuAlbum = remember(msgs, m.id) { computePhotoAlbums(msgs).first[m.id] }
            val albumMsgs = menuAlbum ?: listOf(m)
            val canReply = group?.left != true && m.kind != MsgKind.CALL
            val statusText = when {
                !m.outgoing -> s["st_received"]
                m.status >= MsgStatus.READ -> s["st_read"]
                m.status >= MsgStatus.DELIVERED -> s["st_delivered"]
                m.status >= MsgStatus.SENT -> s["st_sent"]
                else -> s["st_pending"]
            }
            // --- Подробнее: сведения о сообщении
            val details = buildList {
                add(MenuAction(Ic.Timer, (if (m.outgoing) s["sent_at"] else s["received_at"]) + " " + formatTime(m.ts),
                    java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(m.ts)), tint = MenuColors.Info))
                if (isGroup && m.outgoing) {
                    val total = ((group?.members?.size ?: 1) - 1).coerceAtLeast(0)
                    add(MenuAction(Ic.Check, s["delivered_of"] + ": " + (total - m.pendingTo.size).coerceAtLeast(0) + " / " + total,
                        s["delivered_hint"], tint = MenuColors.Share))
                } else add(MenuAction(Ic.Check, statusText, if (m.outgoing) s["status_hint"] else nameOf(m), tint = MenuColors.Share))
                if (m.edited) add(MenuAction(Ic.Edit, s["edited"], s["edited_hint"], tint = MenuColors.Edit,
                    // Подпункты — вся история правок (от самой первой версии до предпоследней); нажатие копирует её текст.
                    children = (m.editHistory.map { (txt, at) -> formatTime(at) to txt } +
                        listOf(s["edited"] + " · " + formatTime(m.ts) to m.text)).mapIndexed { idx, (title, txt) ->
                        MenuAction(Ic.ContentCopy, title, txt, tint = MenuColors.Edit) {
                            copyToClipboard(ctx, txt); toast(ctx, s["copied"])
                        }
                    }))
                if (m.expiresAt > 0) add(MenuAction(Ic.Timer, s["disappears_at"] + " " + formatTime(m.expiresAt), s["disappears_hint"], tint = MenuColors.Delete))
                if (f != null) add(MenuAction(Ic.InsertDriveFile, m.fileName ?: s["file"], Images.humanSize(store.media(f).length()), tint = MenuColors.Open))
            }
            // --- Файл: открыть / поделиться
            val fileMenu = if (f != null && m.kind in setOf(MsgKind.PHOTO, MsgKind.FILE, MsgKind.VIDEO, MsgKind.VOICE)) listOf(
                MenuAction(Ic.ExitToApp, s["file_open"], s["file_open_hint"], tint = MenuColors.Open) { openMedia(ctx, store.media(f), m.fileName, share = false) },
                MenuAction(Ic.Send, s["share"], s["share_hint"], tint = MenuColors.Share) { openMedia(ctx, store.media(f), m.fileName, share = true) }
            ) else null
            // --- Удаление
            val deleteMenu = buildList {
                add(MenuAction(Ic.Delete, s["delete_for_me"], s["delete_me_hint"], danger = true) { albumMsgs.forEach { store.deleteMessage(it.id) } })
                if (m.kind != MsgKind.CALL && (!isGroup || m.outgoing))
                    add(MenuAction(Ic.Delete, s["delete_for_all"], if (isGroup) s["delete_all_hint_group"] else s["delete_all_hint"], danger = true) {
                        albumMsgs.forEach { node.deleteForAll(peerId, it.id) }
                    })
            }
            val groups = listOf(
                buildList {
                    if (m.kind == MsgKind.CALL) add(MenuAction(Ic.Call, s["call_back"], s["call_back_hint"], tint = MenuColors.Call) { call(m.text.startsWith("1")) })
                    if (canReply) add(MenuAction(Ic.Reply, s["reply"], s["reply_hint_menu"], tint = MenuColors.Reply) { replyTo = m; editing = null; keyboard?.show() })
                    if (m.kind == MsgKind.TEXT) add(MenuAction(Ic.ContentCopy, s["copy"], s["copy_hint"], tint = MenuColors.Copy) {
                        copyToClipboard(ctx, m.text); toast(ctx, s["copied"])
                    })
                    if (m.kind == MsgKind.TEXT && m.outgoing && group?.left != true) add(MenuAction(Ic.Edit, s["edit_msg"], s["edit_hint"], tint = MenuColors.Edit) {
                        editing = m; replyTo = null
                        text = TextFieldValue(m.text, TextRange(m.text.length))
                        keyboard?.show()
                    })
                },
                buildList {
                    if (m.kind != MsgKind.CALL) add(MenuAction(Ic.Forward, s["forward"], s["forward_hint_menu"], tint = MenuColors.Share) { forwardList = albumMsgs })
                    add(MenuAction(Ic.Check, s["select"], s["select_hint"], tint = MenuColors.Reply) { selected.addAll(albumMsgs.map { it.id }.filter { it !in selected }) })
                    if (m.kind != MsgKind.CALL && group?.left != true) {
                        val isPin = store.isPinned(peerId, m.id)
                        val forAllHint = if (isGroup) s["pin_all_hint_group"] else s["pin_all_hint"]
                        add(MenuAction(if (isPin) Ic.PinOff else Ic.Pin, if (isPin) s["unpin"] else s["pin"],
                            if (isPin) s["unpin_hint"] else s["pin_hint"], tint = MenuColors.Edit, children = listOf(
                                MenuAction(if (isPin) Ic.PinOff else Ic.Pin, s["pin_for_all"], forAllHint, tint = MenuColors.Edit) {
                                    node.pin(peerId, m.id, on = !isPin, forAll = true); pinIndex = Int.MAX_VALUE
                                    toast(ctx, if (isPin) s["unpinned"] else s["pinned"])
                                },
                                MenuAction(if (isPin) Ic.PinOff else Ic.Pin, s["pin_for_me"], s["pin_me_hint"], tint = MenuColors.Info) {
                                    node.pin(peerId, m.id, on = !isPin, forAll = false); pinIndex = Int.MAX_VALUE
                                    toast(ctx, if (isPin) s["unpinned"] else s["pinned"])
                                }
                            )))
                    }
                },
                buildList {
                    if (fileMenu != null) add(MenuAction(Ic.InsertDriveFile, s["file_menu"], m.fileName ?: s["file_menu_hint"], tint = MenuColors.Open, children = fileMenu))
                    if (m.kind == MsgKind.STICKER && f != null) add(MenuAction(Ic.Collections, s["save_sticker"], s["save_sticker_hint"], tint = MenuColors.Sticker) {
                        store.saveReceivedSticker(f, s["saved_stickers"]); toast(ctx, s["sticker_saved"])
                    })
                    add(MenuAction(Ic.Info, s["msg_details"], statusText + " · " + formatTime(m.ts), tint = MenuColors.Info, children = details))
                },
                listOf(
                    if (deleteMenu.size > 1) MenuAction(Ic.Delete, s["delete"], s["delete_hint"], danger = true, children = deleteMenu)
                    else deleteMenu.first()
                )
            )
            GlassMessageMenu(
                row = menuRow, bubble = menuBubble, origin = boxOrigin, alignEnd = m.outgoing,
                reactions = QUICK_REACTIONS, myReaction = m.reactions[store.myId],
                onReact = { e -> node.react(peerId, m.id, if (m.reactions[store.myId] == e) null else e) },
                groups = groups, onDismiss = { menuFor = null }
            ) {
                MessageBubble(m, nameOf, showSender = isGroup, album = menuAlbum, onMenu = { _, _ -> menuFor = null }, onOpenPhoto = { _, _ -> })
            }
        }

        // Пока держат кнопку: большой круг с микрофоном под пальцем и «замок» над ним — как в Telegram
        if (recHolding && micCenter != Offset.Zero) {
            val c0 = micCenter - boxOrigin
            val lockK = (-recDragY / recLockPx).coerceIn(0f, 1f)
            val pulse by rememberInfiniteTransition(label = "mic").animateFloat(
                1f, 1.12f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "pulse")
            val circle = 84.dp
            val circlePx = with(density) { circle.toPx() }
            Box(Modifier.offset {
                IntOffset((c0.x - circlePx / 2 + recDragX * 0.6f).roundToInt(), (c0.y - circlePx / 2 + recDragY * 0.6f).roundToInt())
            }.size(circle).graphicsLayer { scaleX = pulse; scaleY = pulse }
                .shadow(10.dp, CircleShape).clip(CircleShape).background(Color(t.accent)),
                contentAlignment = Alignment.Center) {
                Icon(Ic.Mic, null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
            val lockW = 44.dp; val lockH = 86.dp
            val lwPx = with(density) { lockW.toPx() }; val lhPx = with(density) { lockH.toPx() }
            val lockTop = c0.y - circlePx / 2 - lhPx - with(density) { 24.dp.toPx() } + recDragY * 0.3f
            Column(Modifier.offset { IntOffset((c0.x - lwPx / 2).roundToInt(), lockTop.roundToInt()) }
                .size(lockW, lockH).shadow(6.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp))
                .background(Color(t.background)),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                Icon(Ic.Lock, null, tint = if (lockK > 0.95f) Color(t.accent) else Color(t.secondary), modifier = Modifier.size(22.dp))
                Text("⌃", color = Color(t.accent).copy(alpha = 0.4f + 0.6f * lockK), fontSize = 18.sp,
                    modifier = Modifier.graphicsLayer { translationY = -lockK * 10f })
            }
        }
    }

    viewer?.let { f ->
        val close = { viewer = null; viewerSecure = false; viewerList = emptyList() }
        if (viewerList.size > 1) PhotoGalleryViewer(viewerList, viewerStart, secure = viewerSecure, onDismiss = close)
        else PhotoViewer(f, secure = viewerSecure, onDismiss = close)
    }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text(s["ok"]) } },
            title = { Text(s["safety_code"]) },
            text = {
                Column {
                    val ik = peer?.identityKey
                    val ikBytes = ik?.let { P2PNode.tryUnb64(it) }
                    if (ikBytes != null) {
                        Text(Identity.safetyCode(app.identity.publicKey, ikBytes),
                            fontSize = 19.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(s["safety_hint"])
                        Spacer(Modifier.height(8.dp))
                        if (peer?.verified == true) Text("✔ " + s["verified"], color = Color(0xFF43A047), fontWeight = FontWeight.SemiBold)
                        else Button(onClick = { store.updatePeer(peerId) { it.copy(verified = true) } },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(t.accent))) { Text(s["mark_verified"]) }
                    } else Text(s["not_connected"])
                    Spacer(Modifier.height(10.dp))
                    Text("ID: $peerId", fontSize = 12.sp, color = Color(t.secondary))
                    peer?.let { pp -> pp.host?.let { Text("$it:${pp.port}", fontSize = 12.sp, color = Color(t.secondary)) } }
                    Spacer(Modifier.height(6.dp))
                    Text(s["pending_hint"], fontSize = 12.sp, color = Color(t.secondary))
                }
            }
        )
    }

    if (showChatSound) ChatSoundDialog(peerId, onDismiss = { showChatSound = false })
    if (showMute) MuteDialog(peerId, onDismiss = { showMute = false })
    if (showPinList && pinned.isNotEmpty()) PinnedListDialog(pinned, nameOf, preview = { node.preview(it, s) },
        onDismiss = { showPinList = false },
        onJump = { pm -> showPinList = false; pinIndex = pinned.indexOf(pm); jumpTo(pm.id) },
        onUnpin = { pm -> node.pin(peerId, pm.id, on = false, forAll = true) },
        onUnpinAll = { showPinList = false; unpinAllAsk = true })
    if (unpinAllAsk) UnpinAllDialog(pinned.size, isGroup, onDismiss = { unpinAllAsk = false }) { forAll ->
        node.unpinAll(peerId, forAll); toast(ctx, s["unpinned"])
    }
    forwardList?.let { list ->
        ForwardDialog(list.size, onDismiss = { forwardList = null }) { targets ->
            if (TRASH_ID in targets) list.forEach { m -> store.addToTrash(m.kind, m.text, m.file, m.fileName, m.fwdFrom ?: authorOf(m)) }
            val realTargets = targets.filter { it != TRASH_ID }
            if (realTargets.isNotEmpty()) node.forward(list, realTargets, authorOf)
            forwardList = null; selected.clear()
            toast(ctx, s["forwarded"])
            val only = realTargets.singleOrNull()
            if (only != null && only != peerId) nav.go(Screen.Chat(only))
        }
    }
    if (deleteMany) DeleteManyDialog(selMsgs.size, canForAll = selMsgs.all { it.kind != MsgKind.CALL && (!isGroup || it.outgoing) },
        isGroup = isGroup, onDismiss = { deleteMany = false }) { forAll ->
        selMsgs.forEach { mm -> if (forAll) node.deleteForAll(peerId, mm.id) else store.deleteMessage(mm.id) }
        selected.clear()
    }

    if (attachMenu) {
        var recentPhotos by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
        LaunchedEffect(Unit) {
            recentPhotos = withContext(Dispatchers.IO) {
                runCatching {
                    val out = mutableListOf<android.net.Uri>()
                    val proj = arrayOf(MediaStore.Images.Media._ID)
                    ctx.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        proj, null, null,
                        "${MediaStore.Images.Media.DATE_ADDED} DESC"
                    )?.use { c ->
                        val col = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                        while (c.moveToNext() && out.size < 15) {
                            out += ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(col))
                        }
                    }
                    out
                }.getOrDefault(emptyList())
            }
        }
        ModalBottomSheet(
            onDismissRequest = { attachMenu = false },
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            containerColor = Color(t.background),
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
                if (recentPhotos.isNotEmpty()) {
                    Text(
                        s["gallery"],
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = Color(t.secondary),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recentPhotos, key = { it.toString() }) { uri ->
                            val thumb by produceState<ImageBitmap?>(null, uri) {
                                value = withContext(Dispatchers.IO) {
                                    runCatching {
                                        if (Build.VERSION.SDK_INT >= 29) {
                                            ctx.contentResolver.loadThumbnail(uri, android.util.Size(240, 240), null).asImageBitmap()
                                        } else {
                                            Images.loadSquare(ctx, uri, 240)?.asImageBitmap()
                                        }
                                    }.getOrNull()
                                }
                            }
                            Box(
                                Modifier.size(80.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(t.bubbleIn))
                                    .clickable { attachMenu = false; sendPhotoUri(uri) },
                                contentAlignment = Alignment.Center
                            ) {
                                val img = thumb
                                if (img != null) {
                                    Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Icon(Ic.Image, null, tint = Color(t.secondary))
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        Triple(Ic.Photo, s["photo"], Color(t.accent)) to {
                            attachMenu = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        Triple(Ic.InsertDriveFile, s["file"], Color(0xFF5C6BC0)) to {
                            attachMenu = false
                            filePicker.launch(arrayOf("*/*"))
                        },
                        Triple(Ic.Videocam, s["camera"], Color(0xFFEF5350)) to {
                            attachMenu = false
                            recordVideo()
                        }
                    ).forEach { (meta, action) ->
                        val (icon, label, color) = meta
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = action).padding(10.dp)
                        ) {
                            Box(
                                Modifier.size(52.dp).clip(CircleShape).background(color.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, null, tint = color, modifier = Modifier.size(26.dp))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(label, fontSize = 13.sp, color = Color(t.text), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    if (showTimer) {
        AlertDialog(
            onDismissRequest = { showTimer = false },
            confirmButton = { TextButton(onClick = { showTimer = false }) { Text(s["ok"]) } },
            title = { Text(s["disappearing"]) },
            text = {
                Column {
                    Text(s["timer_hint"], fontSize = 13.sp, color = Color(t.secondary))
                    TIMER_OPTIONS.forEach { (sec, label) ->
                        Row(Modifier.fillMaxWidth().clickable { node.setTimer(peerId, sec); showTimer = false },
                            verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = (group?.disappearSec ?: peer?.disappearSec ?: 0) == sec, onClick = { node.setTimer(peerId, sec); showTimer = false })
                            Text(s[label])
                        }
                    }
                }
            }
        )
    }

}

@Composable
private fun ReplyQuote(replyId: String, nameOf: (ChatMessage) -> String, onJump: (String) -> Unit = {}) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val app = IllusionApp.instance
    val orig = app.store.message(replyId)
    // Тап по цитате переносит к оригинальному сообщению в чате (как по закреплённому/результату поиска).
    // Если оригинал удалён — переход бессмысленен, строка остаётся некликабельной.
    Row(Modifier.padding(bottom = 4.dp).clip(RoundedCornerShape(6.dp)).background(Color(t.accent).copy(alpha = 0.12f))
        .let { if (orig != null) it.clickable { onJump(replyId) } else it }) {
        Box(Modifier.width(3.dp).height(38.dp).background(Color(t.accent)))
        Column(Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
            Text(if (orig == null) "—" else nameOf(orig),
                color = Color(t.accent), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
            Text(if (orig == null) s["message_deleted"] else app.node.preview(orig, s),
                color = Color(t.text), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Reactions(m: ChatMessage) {
    if (m.reactions.isEmpty()) return
    val t = LocalAppTheme.current
    Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        m.reactions.values.groupingBy { it }.eachCount().forEach { (e, n) ->
            // key(e) даёт каждому новому эмодзи свою identity: когда реакция появляется
            // впервые, запускается анимация "выскакивания" пружиной с лёгким перелётом,
            // а не мгновенное появление плашки.
            key(e) {
                val scale = remember { Animatable(0.3f) }
                val fade = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    launch { fade.animateTo(1f, tween(140)) }
                    scale.animateTo(1.15f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
                    scale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
                }
                val noto = if (NotoEmoji.volumetric) NotoEmoji.byText[e] else null
                Row(Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = fade.value }
                    .clip(RoundedCornerShape(10.dp)).background(Color(t.accent).copy(alpha = 0.18f))
                    .padding(horizontal = 6.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (noto != null) NotoStatic(noto, 17.dp) else Text(e, fontSize = 14.sp, color = Color(t.text))
                    if (n > 1) Text(" $n", fontSize = 13.sp, color = Color(t.text))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(m: ChatMessage, nameOf: (ChatMessage) -> String, showSender: Boolean,
                  groupedAbove: Boolean = false, groupedBelow: Boolean = false,
                  album: List<ChatMessage>? = null,
                  onMenu: (row: Rect, bubble: Rect) -> Unit, onOpenPhoto: (File, Boolean) -> Unit, onLongPress: (() -> Unit)? = null,
                  onJumpToReply: (String) -> Unit = {}) {
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val store = IllusionApp.instance.store
    val node = IllusionApp.instance.node
    var likeBurst by remember(m.id) { mutableStateOf(0) }
    val align = if (m.outgoing) Alignment.End else Alignment.Start
    val topCorner = if (groupedAbove) 6.dp else 18.dp
    val tailCorner = if (groupedBelow) 6.dp else 4.dp
    // Последнее сообщение в цепочке подряд (groupedBelow == false) получает настоящий
    // заострённый «хвостик» у внешнего нижнего угла — как в iMessage/Telegram, а не только
    // уменьшенный радиус скругления.
    val density = LocalDensity.current
    val showTail = !groupedBelow && m.kind != MsgKind.STICKER
    val shape = remember(groupedAbove, groupedBelow, m.outgoing, showTail) {
        tailedBubbleShape(density, outgoing = m.outgoing, topCorner = topCorner, tailCorner = tailCorner, showTail = showTail)
    }
    val bubbleColor = Color(if (m.outgoing) t.bubbleOut else t.bubbleIn)
    val file = m.file?.let { store.media(it) }
    var showFile by remember(m.id) { mutableStateOf(false) }
    if (showFile && file != null) FileViewer(file, m.fileName, secure = m.expiresAt > 0) { showFile = false }
    var showStickerPack by remember(m.id) { mutableStateOf(false) }
    if (showStickerPack && m.file != null) StickerPackDialog(m.file, m.peerId, m.id) { showStickerPack = false }
    // Где на экране строка и сам «пузырь» — по ним стеклянное меню встаёт ровно на место сообщения
    var rowRect by remember { mutableStateOf(Rect.Zero) }
    var bubbleRect by remember { mutableStateOf(Rect.Zero) }
    val haptic = LocalHapticFeedback.current
    val openMenu: () -> Unit = { onMenu(rowRect, if (bubbleRect == Rect.Zero) rowRect else bubbleRect) }
    val openMenuWithHaptic: () -> Unit = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); openMenu() }
    // Одно нажатие — меню. Фото, файл и видео-кружок по нажатию открываются, меню (и реакции) у них — долгим нажатием
    val click: () -> Unit = when {
        m.kind == MsgKind.PHOTO && file != null -> ({ onOpenPhoto(file, m.expiresAt > 0) })
        m.kind == MsgKind.FILE && file != null -> ({ showFile = true })
        m.kind == MsgKind.STICKER && file != null -> ({ showStickerPack = true })
        else -> openMenu
    }
    val mod = Modifier.widthIn(max = 300.dp)
        .onGloballyPositioned { bubbleRect = it.boundsInRoot() }
        .combinedClickable(onClick = click, onLongClick = onLongPress ?: openMenuWithHaptic,
            onDoubleClick = if (m.kind == MsgKind.PHOTO) ({
                node.react(m.peerId, m.id, if (m.reactions[store.myId] == "\u2764\ufe0f") null else "\u2764\ufe0f")
                likeBurst++
            }) else null)
    val s = LocalStrings.current

    if (m.kind == MsgKind.CALL) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).onGloballyPositioned { rowRect = it.boundsInRoot() }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(IllusionApp.instance.node.callLabel(m, s) + "  " + formatTime(m.ts), color = Color.White, fontSize = 13.sp,
                modifier = Modifier.onGloballyPositioned { bubbleRect = it.boundsInRoot() }
                    .clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.35f))
                    .combinedClickable(onClick = openMenu, onLongClick = onLongPress ?: openMenuWithHaptic).padding(horizontal = 12.dp, vertical = 4.dp))
            Reactions(m)
        }
        return
    }
    val senderLabel: @Composable () -> Unit = {
        Column {
            if (showSender && !m.outgoing && !groupedAbove) Text(nameOf(m), color = avatarColor(m.sender ?: ""), fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp, maxLines = 1)
            m.fwdFrom?.let { from ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 2.dp)) {
                    Icon(Ic.Forward, null, tint = Color(t.accent), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s["forwarded_from"] + " " + from, color = Color(t.accent), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    val bigEmoji = if (m.kind == MsgKind.TEXT) remember(m.text, store.emojis.size, NotoEmoji.volumetric, NotoEmoji.own) {
        NotoEmoji.bigEmojiTokens(m.text, store.emojis.map { it.code }.toSet())
    } else null

    Column(
        Modifier.fillMaxWidth()
            .onGloballyPositioned { rowRect = it.boundsInRoot() }
            .padding(top = if (groupedAbove) 1.dp else 3.dp, bottom = if (groupedBelow) 1.dp else 3.dp),
        horizontalAlignment = align
    ) {
        if (bigEmoji != null) Column(mod, horizontalAlignment = align) {
            senderLabel()
            m.replyTo?.let { ReplyQuote(it, nameOf, onJumpToReply) }
            BigEmojiRow(bigEmoji)
            Reactions(m)
            MetaRow(m, pill = true)
        } else when (m.kind) {
            MsgKind.STICKER -> Column(mod, horizontalAlignment = align) {
                senderLabel()
                m.replyTo?.let { ReplyQuote(it, nameOf, onJumpToReply) }
                if (file != null) StickerImage(file, Modifier.size(170.dp)) else Text("🖼", fontSize = 64.sp)
                Reactions(m)
                MetaRow(m, pill = true)
            }
            MsgKind.VIDEO -> Column(mod, horizontalAlignment = align) {
                senderLabel()
                m.replyTo?.let { ReplyQuote(it, nameOf, onJumpToReply) }
                file?.let { VideoCircle(it) }
                Reactions(m)
                MetaRow(m, pill = true)
            }
            else -> {
                // Флагманский вид пузыря: исходящие — мягкий градиент на основе bubbleOut,
                // входящие — матовое "стекло" (тот же компонент, что в шапке/панели ввода),
                // вместо плоской сплошной заливки.
                val bubbleContent: @Composable () -> Unit = {
                    Column(Modifier.padding(horizontal = if (m.kind == MsgKind.PHOTO) 4.dp else 10.dp, vertical = if (m.kind == MsgKind.PHOTO) 4.dp else 6.dp),
                        horizontalAlignment = Alignment.End) {
                        Box(Modifier.align(Alignment.Start).padding(horizontal = if (m.kind == MsgKind.PHOTO) 6.dp else 0.dp)) { senderLabel() }
                        m.replyTo?.let { Box(Modifier.align(Alignment.Start)) { ReplyQuote(it, nameOf, onJumpToReply) } }
                        when (m.kind) {
                            MsgKind.TEXT -> Column(Modifier.align(Alignment.Start)) {
                                EmojiText(m.text, Color(t.text))
                                // Если в тексте есть ссылка — показываем превью сайта (картинка+заголовок+описание),
                                // как в Telegram. Загружается локально на устройстве при показе сообщения.
                                LinkPreview.firstUrl(m.text)?.let { url ->
                                    LinkPreviewCard(url, t)
                                }
                            }
                            MsgKind.PHOTO -> {
                                if (album != null && album.size > 1) PhotoAlbumGrid(album,
                                    onOpen = { f, sec -> onOpenPhoto(f, sec) },
                                    onLong = onLongPress ?: openMenuWithHaptic)
                                else {
                                val img by produceState<ImageBitmap?>(null, m.file) {
                                    value = withContext(Dispatchers.IO) { file?.let { Images.load(it, 1024) } }
                                }
                                val loaded = img
                                Box(contentAlignment = Alignment.Center) {
                                    if (loaded != null) Image(loaded, null,
                                        Modifier.widthIn(max = 280.dp).heightIn(max = 340.dp).clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Fit)
                                    else ShimmerBox(Modifier.width(220.dp).height(220.dp))
                                    // Двойной тап по фото: увеличивающееся и тающее сердечко, как в Instagram.
                                    if (likeBurst > 0) {
                                        val burstScale = remember(likeBurst) { Animatable(0.3f) }
                                        val burstAlpha = remember(likeBurst) { Animatable(1f) }
                                        LaunchedEffect(likeBurst) {
                                            launch { burstScale.animateTo(1.25f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)) }
                                            delay(260); burstAlpha.animateTo(0f, tween(260))
                                        }
                                        Text("\u2764\ufe0f", fontSize = 64.sp, modifier = Modifier.graphicsLayer {
                                            scaleX = burstScale.value; scaleY = burstScale.value; alpha = burstAlpha.value
                                        })
                                    }
                                }
                                }
                                // Подпись к фото (если отправитель её добавил) — под самой картинкой.
                                if (m.text.isNotBlank()) Box(Modifier.widthIn(max = 280.dp).padding(start = 6.dp, end = 6.dp, top = 4.dp)) {
                                    EmojiText(m.text, Color(t.text))
                                }
                            }
                            MsgKind.FILE -> Box(Modifier.align(Alignment.Start)) { FileBubbleContent(file, m.fileName) }
                            else -> file?.let { VoiceBubble(it) }
                        }
                        Box(Modifier.align(Alignment.Start)) { Reactions(m) }
                        Box(Modifier.padding(horizontal = if (m.kind == MsgKind.PHOTO) 6.dp else 0.dp)) { MetaRow(m, pill = false) }
                    }
                }
                if (m.outgoing) Box(mod.clip(shape).background(t.bubbleOutBrush())) { bubbleContent() }
                else GlassSurface(state = null, shape = shape, modifier = mod, blur = 20.dp, tintColor = bubbleColor) { bubbleContent() }
            }
        }
    }
}

/** Группирует подряд идущие фото от одного отправителя, отправленные одной пачкой
 *  (с разницей не больше 4 секунд, подпись/ответ — только у первого), в альбомы до 10 фото.
 *  Возвращает: id первого фото -> все фото альбома (по времени) и набор id остальных (скрытых в ленте). */
private fun computePhotoAlbums(msgs: List<ChatMessage>): Pair<Map<String, List<ChatMessage>>, Set<String>> {
    val heads = HashMap<String, List<ChatMessage>>()
    val hidden = HashSet<String>()
    var cur = ArrayList<ChatMessage>()
    fun flush() {
        if (cur.size > 1) { heads[cur[0].id] = cur.toList(); cur.drop(1).forEach { hidden.add(it.id) } }
        cur = ArrayList()
    }
    for (m in msgs) {
        val isPhoto = m.kind == MsgKind.PHOTO && m.file != null
        val prev = cur.lastOrNull()
        val joins = isPhoto && prev != null && cur.size < 10 &&
            prev.peerId == m.peerId && prev.outgoing == m.outgoing &&
            (m.outgoing || prev.sender == m.sender) &&
            m.ts - prev.ts in 0L..4000L &&
            m.text.isBlank() && m.replyTo == null && m.fwdFrom == null
        if (joins) cur.add(m) else { flush(); if (isPhoto) cur.add(m) }
    }
    flush()
    return heads to hidden
}

/** Раскладка альбома по рядам: 2 → [2], 3 → [1,2], 4 → [2,2], дальше ряды по 3 (без одиночки в конце). */
private fun albumRows(n: Int): List<Int> = when (n) {
    1 -> listOf(1); 2 -> listOf(2); 3 -> listOf(1, 2); 4 -> listOf(2, 2)
    else -> {
        val rows = ArrayList<Int>()
        var left = n
        while (left > 0) {
            when {
                left == 4 -> { rows += 2; rows += 2; left = 0 }
                left <= 3 -> { rows += left; left = 0 }
                else -> { rows += 3; left -= 3 }
            }
        }
        rows
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoAlbumGrid(album: List<ChatMessage>, onOpen: (File, Boolean) -> Unit, onLong: () -> Unit) {
    val store = IllusionApp.instance.store
    val rows = remember(album.size) { albumRows(album.size) }
    Column(Modifier.width(264.dp).clip(RoundedCornerShape(12.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        var start = 0
        rows.forEach { cnt ->
            val h = when (cnt) { 1 -> 180.dp; 2 -> 130.dp; else -> 87.dp }
            val part = album.subList(start, start + cnt)
            start += cnt
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                part.forEach { pm ->
                    val f = pm.file?.let { store.media(it) }
                    val img by produceState<ImageBitmap?>(null, pm.file) {
                        value = withContext(Dispatchers.IO) { f?.let { Images.load(it, 512) } }
                    }
                    Box(Modifier.weight(1f).height(h).clip(RoundedCornerShape(4.dp))
                        .combinedClickable(onClick = { if (f != null) onOpen(f, pm.expiresAt > 0) }, onLongClick = onLong)) {
                        val loaded = img
                        if (loaded != null) Image(loaded, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else ShimmerBox(Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(m: ChatMessage, pill: Boolean) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val mod = if (pill) Modifier.padding(top = 2.dp).clip(RoundedCornerShape(10.dp))
        .background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 6.dp, vertical = 1.dp) else Modifier
    val color = if (pill) Color.White else Color(t.secondary)
    Row(mod, verticalAlignment = Alignment.CenterVertically) {
        if (IllusionApp.instance.store.isPinned(m.peerId, m.id)) Icon(Ic.Pin, null, tint = color, modifier = Modifier.padding(end = 2.dp).size(11.dp))
        if (m.expiresAt > 0) Text("⏱ ", fontSize = 10.sp, color = color)
        if (m.edited) Text(s["edited"] + " ", fontSize = 11.sp, color = color)
        Text(formatTime(m.ts), fontSize = 11.sp, color = color)
        if (m.outgoing) {
            val themes = IllusionApp.instance.themes
            Spacer(Modifier.width(3.dp))
            // Галочки проявляются одна за другой с лёгким масштабом, а не мгновенно подменяются.
            AnimatedContent(
                targetState = m.status,
                transitionSpec = { (fadeIn(tween(180)) + scaleIn(initialScale = 0.6f, animationSpec = tween(180))) togetherWith fadeOut(tween(120)) },
                label = "status_check"
            ) { st ->
                Text(
                    when (st) { MsgStatus.PENDING -> themes.pendingIcon; MsgStatus.SENT -> themes.checkIcon; else -> themes.checkIcon + themes.checkIcon },
                    fontSize = 11.sp,
                    color = if (pill) Color.White else if (st >= MsgStatus.READ) Color(t.accent) else Color(t.secondary)
                )
            }
        }
    }
}

/** Текст со смайликами: свои «:code:» и объёмные Noto заменяются картинками прямо в строке. */
@Composable
fun EmojiText(text: String, color: Color, fontSize: TextUnit = 16.sp) {
    val store = IllusionApp.instance.store
    val emojiMap = store.emojis.associateBy { it.code }
    // (позиция, длина, id картинки)
    val spans = remember(text, emojiMap.keys, NotoEmoji.volumetric) {
        val list = mutableListOf<Triple<IntRange, String, String>>()
        P2PNode.EMOJI_RE.findAll(text).filter { it.groupValues[1] in emojiMap }
            .forEach { list += Triple(it.range, it.value, "c:" + it.groupValues[1]) }
        if (NotoEmoji.volumetric) NotoEmoji.REGEX.findAll(text).forEach { m ->
            if (list.none { it.first.first <= m.range.last && m.range.first <= it.first.last })
                NotoEmoji.byText[m.value]?.let { list += Triple(m.range, m.value, "n:" + it.cp) }
        }
        list.sortedBy { it.first.first }
    }
    if (spans.isEmpty()) { Text(text, color = color, fontSize = fontSize); return }
    val sz = (fontSize.value * 1.3f).sp
    val annotated = buildAnnotatedString {
        var last = 0
        spans.forEach { (r, raw, id) ->
            append(text.substring(last, r.first))
            appendInlineContent(id, raw)
            last = r.last + 1
        }
        if (last < text.length) append(text.substring(last).removePrefix("\uFE0F"))
    }
    val inline = spans.map { it.third }.toSet().associateWith { id ->
        InlineTextContent(Placeholder(sz, sz, PlaceholderVerticalAlign.Center)) {
            if (id.startsWith("c:")) {
                val code = id.removePrefix("c:")
                val mediaFile = remember(code, emojiMap[code]?.file) { emojiMap[code]?.let { store.media(it.file) } }
                if (mediaFile != null && mediaFile.exists()) StickerImage(mediaFile, Modifier.fillMaxSize(), 128)
            } else {
                val e = NotoEmoji.ALL.firstOrNull { it.cp == id.removePrefix("n:") }
                val img = remember(id, NotoEmoji.own) { e?.let { NotoEmoji.static(it.cp) } }
                if (img != null) Image(img, e?.emoji, Modifier.fillMaxSize())
            }
        }
    }
    Text(annotated, color = color, fontSize = fontSize, inlineContent = inline)
}

/** Сообщение из 1–3 смайликов: крупно и без «пузыря», объёмные — с анимацией, как в Telegram. */
@Composable
fun BigEmojiRow(tokens: List<String>) {
    val store = IllusionApp.instance.store
    val size = when (tokens.size) { 1 -> 116.dp; 2 -> 92.dp; else -> 76.dp }
    Row(verticalAlignment = Alignment.CenterVertically) {
        tokens.forEach { tok ->
            val noto = NotoEmoji.byText[tok]
            if (noto != null) NotoAnimated(noto, size)
            else {
                val code = tok.trim(':')
                val e = store.emojis.firstOrNull { it.code == code }
                val mediaFile = remember(code, e?.file) { e?.let { store.media(it.file) } }
                if (mediaFile != null && mediaFile.exists()) StickerImage(mediaFile, Modifier.size(size), 256) else Text(tok, fontSize = 40.sp)
            }
        }
    }
}

@Composable
fun VoiceBubble(file: File) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val playing = AudioPlayer.current == file.absolutePath
    var progress by remember { mutableFloatStateOf(0f) }
    val duration by produceState(0L, file.absolutePath) {
        value = withContext(Dispatchers.IO) { Images.durationMs(file) }
    }
    // Пока настоящая форма волны декодируется (или если не вышло) — показываем те же
    // псевдослучайные полоски, что и раньше, чтобы не было пустого места; как только
    // Images.waveform() вернёт реальные амплитуды из самого аудио — подменяем плавно.
    val fallbackBars = remember(file) { val r = Random(file.name.hashCode()); List(32) { 0.25f + r.nextFloat() * 0.75f } }
    val bars by produceState(fallbackBars, file.absolutePath) {
        value = withContext(Dispatchers.IO) { Images.waveform(file, 32) ?: fallbackBars }
    }
    LaunchedEffect(playing) {
        if (playing) while (true) { progress = AudioPlayer.position(); delay(100) } else progress = 0f
    }
    Column(Modifier.width(250.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(Color(t.accent)).clickable { AudioPlayer.toggle(file) },
                contentAlignment = Alignment.Center
            ) { Icon(if (playing) Ic.Pause else Ic.PlayArrow, null, tint = Color.White) }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                val active = Color(t.accent)
                val idle = Color(t.secondary).copy(alpha = 0.5f)
                Canvas(Modifier.fillMaxWidth().height(26.dp)) {
                    val bw = size.width / (bars.size * 1.6f)
                    bars.forEachIndexed { i, h ->
                        val x = i * bw * 1.6f
                        val bh = size.height * h
                        drawRoundRect(
                            color = if (i.toFloat() / bars.size <= progress && playing) active else idle,
                            topLeft = Offset(x, (size.height - bh) / 2), size = Size(bw, bh), cornerRadius = CornerRadius(bw / 2)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(if (playing) (duration * progress).toLong() else duration), fontSize = 12.sp, color = Color(t.secondary), modifier = Modifier.weight(1f))
                    SpeedBadge(AudioPlayer.speed) { AudioPlayer.cycleSpeed() }
                }
            }
        }
        VoiceTranscribeRow(file, t, s)
    }
}

/**
 * Кнопка «Расшифровать» под голосовым сообщением + сам результат распознавания.
 * Если языковая модель Vosk ещё не скачана — сначала предлагает скачать её (один раз на язык).
 */
@Composable
private fun VoiceTranscribeRow(file: File, t: IllusionTheme, s: Strings) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lang = remember { IllusionApp.instance.langs.currentCode }
    var text by remember(file) { mutableStateOf(com.illusion.messenger.voice.VoiceTranscriber.cachedText(file)) }
    var busy by remember(file) { mutableStateOf(false) }
    var downloadProgress by remember(file) { mutableStateOf<Float?>(null) }
    var askDownload by remember(file) { mutableStateOf(false) }
    var failed by remember(file) { mutableStateOf(false) }

    fun runTranscribe() {
        busy = true; failed = false
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                com.illusion.messenger.voice.VoiceTranscriber.transcribe(ctx, file, lang)
            }
            busy = false
            if (result != null) text = result else failed = true
        }
    }

    if (askDownload) {
        val info = com.illusion.messenger.voice.VoiceTranscriber.MODELS[lang]
        AlertDialog(
            onDismissRequest = { if (downloadProgress == null) askDownload = false },
            title = { Text(s["transcribe_model_missing"]) },
            text = {
                Column {
                    Text("${s["transcribe_download"]} (${info?.sizeHint ?: ""})")
                    Spacer(Modifier.height(6.dp))
                    Text(s["transcribe_offline_note"], fontSize = 12.sp, color = Color(t.secondary))
                    downloadProgress?.let { p ->
                        Spacer(Modifier.height(10.dp))
                        Text(s["transcribe_downloading"], fontSize = 12.sp, color = Color(t.secondary))
                    }
                }
            },
            confirmButton = {
                if (downloadProgress == null) TextButton(onClick = {
                    downloadProgress = 0f
                    scope.launch {
                        val ok = runCatching {
                            com.illusion.messenger.voice.VoiceTranscriber.downloadModel(ctx, lang) { p -> downloadProgress = p }
                        }.isSuccess
                        downloadProgress = null; askDownload = false
                        if (ok) runTranscribe() else failed = true
                    }
                }) { Text(s["transcribe_download"]) }
            },
            dismissButton = {
                if (downloadProgress == null) TextButton(onClick = { askDownload = false }) { Text(s["cancel"]) }
            }
        )
    }

    val readyText = text
    when {
        readyText != null -> Text(readyText, fontSize = 13.sp, color = Color(t.text), modifier = Modifier.padding(top = 4.dp))
        else -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp).clickable(enabled = !busy) {
            if (com.illusion.messenger.voice.VoiceTranscriber.isModelReady(ctx, lang)) runTranscribe() else askDownload = true
        }) {
            Icon(Ic.Subtitles, null, tint = Color(t.secondary), modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                when { busy -> s["transcribing"]; failed -> s["transcribe_failed"]; else -> s["transcribe"] },
                fontSize = 12.sp, color = Color(t.secondary)
            )
        }
    }
}

/** Плашка «1x / 1.5x / 2x» для ускорения голосовых и видео-сообщений. */
@Composable
fun SpeedBadge(speed: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    val label = when (speed) { 1.5f -> "1.5x"; 2f -> "2x"; else -> "1x" }
    Text(
        label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        color = if (speed > 1f) Color.White else Color(t.secondary),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (speed > 1f) Color(t.accent) else Color(t.secondary).copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
}

/** «Кружочек» как в Telegram. */
@Composable
fun VideoCircle(file: File) {
    var playing by remember { mutableStateOf(false) }
    val thumb by produceState<ImageBitmap?>(null, file.absolutePath) {
        value = withContext(Dispatchers.IO) { Images.videoThumb(file) }
    }
    val speed = PlaybackSpeed.value
    Box(
        Modifier.size(220.dp).clip(CircleShape).background(Color.Black).clickable { playing = !playing },
        contentAlignment = Alignment.Center
    ) {
        if (playing) {
            SafeVideoSurface(
                file = file,
                modifier = Modifier.fillMaxSize(),
                looping = false,
                muted = false,
                playing = true,
                speed = speed,
                onCompletion = { playing = false },
                onError = { playing = false }
            )
            SpeedBadge(speed, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp)) { PlaybackSpeed.cycle() }
        } else {
            thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Icon(Ic.PlayArrow, null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
        }
    }
}

/** Диалог по тапу на стикер в чате: если файл — из одного из ваших локальных наборов, показывает
 *  весь этот набор (и позволяет сразу отправить любой его стикер сюда же); если это стикер, которого
 *  у вас нет (типичный случай для полученного от собеседника), показывает крупный превью и позволяет
 *  добавить его в один из своих наборов (или создать новый) — без обязательного долгого нажатия. */
@Composable
fun StickerPackDialog(file: String, chatId: String, messageId: String, onDismiss: () -> Unit) {
    val store = IllusionApp.instance.store
    // Набор, присланный вместе с этим сообщением целиком (если отправитель прислал его как набор, не один стикер).
    val received = store.receivedPacks[messageId]
    val node = IllusionApp.instance.node
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val ctx = LocalContext.current
    val ownPack = remember(file) { store.packs.firstOrNull { pk -> pk.stickers.any { it.file == file } } }
    var picking by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color(t.background)) {
            Column(Modifier.padding(16.dp).widthIn(max = 320.dp)) {
                if (ownPack != null) {
                    Text(ownPack.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(t.text))
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(GridCells.Fixed(4), modifier = Modifier.heightIn(max = 280.dp)) {
                        gridItems(ownPack.stickers.distinctBy { it.id }, key = { it.id }) { st ->
                            Box(Modifier.size(70.dp).clickable { node.send(chatId, MsgKind.STICKER, "", st.file); onDismiss() }.padding(4.dp)) {
                                StickerImage(store.media(st.file), Modifier.fillMaxSize(), 200)
                            }
                        }
                    }
                } else if (received != null) {
                    // Отправитель прислал этот стикер вместе с остальными стикерами того же набора —
                    // показываем их все и позволяем добавить сразу весь набор, а не один стикер.
                    Text(received.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(t.text))
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(GridCells.Fixed(4), modifier = Modifier.heightIn(max = 280.dp)) {
                        gridItems(received.files.distinct(), key = { it }) { f ->
                            Box(Modifier.size(70.dp).padding(4.dp)) { StickerImage(store.media(f), Modifier.fillMaxSize(), 200) }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    val addWholeLabel = s["add_to_pack"] + " (" + received.files.size + ")"
                    if (!picking) {
                        Button(onClick = { picking = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(addWholeLabel) }
                    } else if (store.packs.isEmpty()) {
                        TextButton(onClick = { val id = store.createPack(received.name); store.addReceivedPackToPack(received.files, id); onDismiss() }) { Text("+ " + s["new_pack"]) }
                    } else {
                        Column {
                            store.packs.forEach { p -> TextButton(onClick = { store.addReceivedPackToPack(received.files, p.id); toast(ctx, s["sticker_saved"]); onDismiss() }) { Text(p.name) } }
                            TextButton(onClick = { val id = store.createPack(received.name); store.addReceivedPackToPack(received.files, id); onDismiss() }) { Text("+ " + s["new_pack"]) }
                        }
                    }
                } else {
                    Box(Modifier.size(180.dp).align(Alignment.CenterHorizontally), contentAlignment = Alignment.Center) {
                        StickerImage(store.media(file), Modifier.fillMaxSize(), 400)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (!picking) {
                        Button(onClick = { picking = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(s["add_to_pack"]) }
                    } else if (store.packs.isEmpty()) {
                        TextButton(onClick = {
                            val id = store.createPack(s["new_pack"])
                            store.addReceivedStickerToPack(file, id)
                            onDismiss()
                        }) { Text("+ " + s["new_pack"]) }
                    } else {
                        Column {
                            store.packs.forEach { p ->
                                TextButton(onClick = { store.addReceivedStickerToPack(file, p.id); toast(ctx, s["sticker_saved"]); onDismiss() }) { Text(p.name) }
                            }
                            TextButton(onClick = {
                                val id = store.createPack(s["new_pack"])
                                store.addReceivedStickerToPack(file, id)
                                onDismiss()
                            }) { Text("+ " + s["new_pack"]) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text(s["close"]) }
            }
        }
    }
}

/** Панель: стандартные эмодзи / мои смайлики / стикеры. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimatedFavoritesStar(size: androidx.compose.ui.unit.Dp, tint: Color) {
    // Большая анимированная звезда для вкладки «Избранное»: мягко пульсирует и покачивается,
    // с лёгким свечением под ней — привлекает внимание к вкладке, не отвлекая резким движением.
    val inf = rememberInfiniteTransition(label = "fav_star")
    val scale by inf.animateFloat(0.92f, 1.08f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "star_scale")
    val rotation by inf.animateFloat(-8f, 8f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "star_rot")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Icon(
            Ic.Star, null, tint = tint,
            modifier = Modifier.size(size * 0.82f)
                .graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = rotation }
                .shadow(6.dp, androidx.compose.foundation.shape.CircleShape, spotColor = tint, ambientColor = tint)
        )
    }
}

/** Панель: стандартные эмодзи / мои смайлики / стикеры. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmojiStickerPanel(
    onTab: (Int) -> Unit = {},
    onEmoji: (String) -> Unit,
    onSticker: (String) -> Unit,
    onCreateEmoji: () -> Unit,
    onManageStickers: () -> Unit
) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var tab by remember { mutableIntStateOf(0) }
    LaunchedEffect(tab) { onTab(tab) }
    var packIdx by remember { mutableIntStateOf(0) }

    fun toggleFavEmoji(token: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val adding = !store.isFavoriteEmoji(token)
        store.toggleFavoriteEmoji(token)
        toast(ctx, if (adding) s["added_to_trash"] else s["removed_from_trash"])
    }
    fun toggleFavSticker(file: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val adding = !store.isFavoriteSticker(file)
        store.toggleFavoriteSticker(file)
        toast(ctx, if (adding) s["added_to_trash"] else s["removed_from_trash"])
    }

    Column(Modifier.fillMaxWidth().height(300.dp).background(Color(t.background))) {
        ScrollableTabRow(selectedTabIndex = tab, containerColor = Color(t.background), contentColor = Color(t.accent), edgePadding = 8.dp) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { AnimatedFavoritesStar(22.dp, if (tab == 0) Color(t.accent) else Color(t.secondary)) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(s["my_emoji"]) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(s["stickers"]) })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text(s["own_emoji_tab"]) })
            Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text(s["standard"]) })
        }
        when (tab) {
            4 -> LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.fillMaxSize()) {
                gridItems(STANDARD_EMOJI) { e ->
                    val noto = if (NotoEmoji.volumetric) NotoEmoji.byText[e] else null
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                        .combinedClickable(onClick = { onEmoji(e) }, onLongClick = { toggleFavEmoji(e) }), contentAlignment = Alignment.Center) {
                        if (noto != null) NotoStatic(noto, 32.dp) else Text(e, fontSize = 26.sp)
                    }
                }
            }
            1 -> LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.fillMaxSize().padding(4.dp)) {
                item { AddTile(56.dp, onCreateEmoji) }
                gridItems(store.emojis.distinctBy { it.code }, key = { it.code }) { e ->
                    val animatedFile = remember(e.file) { store.media(e.file) }
                    Column(
                        Modifier.combinedClickable(onClick = { onEmoji(":${e.code}: ") }, onLongClick = { toggleFavEmoji(":${e.code}:") })
                            .padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (animatedFile.exists()) StickerImage(animatedFile, Modifier.size(36.dp), 128)
                        Text(e.code, fontSize = 9.sp, color = Color(t.secondary), maxLines = 1)
                    }
                }
            }
            2 -> {
                val packs = store.packs.toList()
                LazyRow(Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(packs.size) { i ->
                        val sel = i == packIdx
                        Text(packs[i].name, color = if (sel) Color.White else Color(t.text), fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                                .background(if (sel) Color(t.accent) else Color(t.bubbleIn))
                                .clickable { packIdx = i }.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                    item {
                        Text("+ " + s["new_pack"], color = Color(t.accent), fontSize = 13.sp,
                            modifier = Modifier.clickable { onManageStickers() }.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                val pack = packs.getOrNull(packIdx.coerceAtMost((packs.size - 1).coerceAtLeast(0)))
                if (pack == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(s["no_packs"], color = Color(t.secondary)) }
                } else LazyVerticalGrid(GridCells.Adaptive(84.dp), Modifier.fillMaxSize()) {
                    item { AddTile(84.dp, onManageStickers) }
                    gridItems(pack.stickers.distinctBy { it.id }, key = { it.id }) { st ->
                        Box(
                            Modifier.size(84.dp)
                                .combinedClickable(onClick = { onSticker(st.file) }, onLongClick = { toggleFavSticker(st.file) })
                                .padding(6.dp)
                        ) {
                            StickerImage(store.media(st.file), Modifier.fillMaxSize(), 256)
                        }
                    }
                }
            }
            // Свои анимированные «Иллюзия» — двигаются прямо в панели, как в Telegram
            3 -> LazyVerticalGrid(GridCells.Adaptive(62.dp), Modifier.fillMaxSize().padding(4.dp)) {
                gridItems(NotoEmoji.ownList, key = { it.cp }) { e ->
                    Box(
                        Modifier.size(62.dp).clip(RoundedCornerShape(14.dp))
                            .combinedClickable(onClick = { onEmoji(e.emoji) }, onLongClick = { toggleFavEmoji(e.emoji) }),
                        contentAlignment = Alignment.Center
                    ) {
                        NotoAnimated(e, 46.dp, forceOwn = true)
                    }
                }
            }
            // «Избранное»: избранные эмодзи и стикеры, добавленные долгим нажатием или автоматически при отправке.
            else -> {   // tab == 0
                val favEmoji = store.favoriteEmoji.distinct()
                val favStickerFiles = store.favoriteStickers.toSet()
                val favStickers = store.packs.flatMap { it.stickers }.filter { it.file in favStickerFiles }.distinctBy { it.id }
                if (favEmoji.isEmpty() && favStickers.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(s["trash_empty"], color = Color(t.secondary), textAlign = TextAlign.Center)
                    }
                } else LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.fillMaxSize().padding(4.dp)) {
                    gridItems(favEmoji, key = { "e:$it" }) { token ->
                        val custom = if (token.startsWith(":") && token.endsWith(":"))
                            store.emojis.firstOrNull { ":${it.code}:" == token } else null
                        Box(
                            Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
                                .combinedClickable(
                                    onClick = { onEmoji(if (custom != null) "$token " else token) },
                                    onLongClick = { toggleFavEmoji(token) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (custom != null) {
                                val img = remember(custom.file) { Images.load(store.media(custom.file), 128) }
                                if (img != null) Image(img, custom.code, Modifier.size(36.dp))
                            } else {
                                val noto = if (NotoEmoji.volumetric) NotoEmoji.byText[token] else null
                                if (noto != null) NotoStatic(noto, 32.dp) else Text(token, fontSize = 26.sp)
                            }
                        }
                    }
                    gridItems(favStickers, key = { "s:${it.id}" }) { st ->
                        Box(
                            Modifier.size(84.dp)
                                .combinedClickable(onClick = { onSticker(st.file) }, onLongClick = { toggleFavSticker(st.file) })
                                .padding(6.dp)
                        ) {
                            StickerImage(store.media(st.file), Modifier.fillMaxSize(), 256)
                        }
                    }
                }
            }
        }
    }
}

/** Подсказки по «:query»: свои смайлики «Иллюзия» по коду + стандартные эмодзи по ключевым словам. */
@Composable
private fun EmojiSearchRow(query: String, onPick: (String) -> Unit) {
    val store = IllusionApp.instance.store
    val t = LocalAppTheme.current
    val custom = remember(query, store.emojis.size) {
        val list = if (query.isBlank()) store.emojis.toList()
        else store.emojis.filter { it.code.contains(query, ignoreCase = true) }
        list.distinctBy { it.code }.take(16)
    }
    val standard = remember(query) { searchStandardEmoji(query, 24) }
    if (custom.isEmpty() && standard.isEmpty()) return
    Box(Modifier.fillMaxWidth()) {
        LazyRow(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(horizontal = 10.dp)
        ) {
            items(custom, key = { "c:" + it.code }) { e ->
                val img = remember(e.file) { Images.load(store.media(e.file), 128) }
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Color(t.text).copy(alpha = 0.08f))
                        .clickable { onPick(":${e.code}: ") },
                    contentAlignment = Alignment.Center
                ) { if (img != null) Image(img, e.code, Modifier.size(28.dp)) }
            }
            items(standard, key = { "s:" + it }) { e ->
                val noto = if (NotoEmoji.volumetric) NotoEmoji.byText[e] else null
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable { onPick(e) },
                    contentAlignment = Alignment.Center
                ) { if (noto != null) NotoStatic(noto, 28.dp) else Text(e, fontSize = 22.sp) }
            }
        }
    }
}

@Composable
fun AddTile(size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Box(
        Modifier.size(size).padding(6.dp).clip(RoundedCornerShape(12.dp)).background(Color(t.bubbleIn)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(Ic.Add, null, tint = Color(t.accent)) }
}
