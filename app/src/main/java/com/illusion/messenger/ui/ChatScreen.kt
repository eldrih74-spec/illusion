package com.illusion.messenger.ui

import com.illusion.messenger.ui.icons.Ic
import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.provider.MediaStore
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.TabRow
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.AudioPlayer
import com.illusion.messenger.media.Images
import com.illusion.messenger.media.VoiceRecorder
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.security.Identity
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

val STANDARD_EMOJI: List<String> = "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😙 😚 😋 😛 😝 😜 🤪 🤨 🧐 🤓 😎 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤬 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😦 😧 😮 😲 🥱 😴 🤤 😪 😵 🤐 🥴 🤢 🤮 🤧 😷 🤒 🤕 🤑 🤠 😈 👿 👻 💀 👽 🤖 🎃 😺 😸 😹 😻 😼 😽 🙀 😿 😾 👋 🤚 ✋ 👌 🤌 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 👍 👎 ✊ 👊 👏 🙌 🙏 💪 ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 💕 💯 🔥 ✨ ⭐ 🌈 ☀️ 🌙 ⚡ 🎉 🎁 🎈 🍕 🍔 🍟 ☕ 🍺 🍷 🐶 🐱 🦊 🐻 🐼 🐸 🦄 🌹 🌸 🍀 🚀 💎 🎵 📷 💡 ✅ ❌ ❓".split(" ").filter { it.isNotBlank() }

val QUICK_REACTIONS = listOf("👍", "❤️", "😂", "😮", "😢", "🔥")
val TIMER_OPTIONS = listOf(0 to "timer_off", 30 to "t_30s", 300 to "t_5m", 3600 to "t_1h", 86400 to "t_1d", 604800 to "t_1w")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatScreen(nav: Nav, peerId: String) {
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
    var panel by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var attachMenu by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<ChatMessage?>(null) }
    var replyTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var searchMode by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var viewer by remember { mutableStateOf<File?>(null) }
    val recorder = remember { VoiceRecorder(ctx) }
    var recording by remember { mutableStateOf(false) }
    var recStart by remember { mutableLongStateOf(0L) }
    var recElapsed by remember { mutableLongStateOf(0L) }
    // Путь, а не File: так он переживает пересоздание экрана, пока открыта камера
    var pendingVideoPath by rememberSaveable { mutableStateOf<String?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var lastTypingSent by remember { mutableLongStateOf(0L) }
    val listState = rememberLazyListState()

    val msgs = if (searchMode && query.isNotBlank())
        allMsgs.filter { it.text.contains(query, true) || (it.fileName?.contains(query, true) == true) } else allMsgs
    val isTyping = (store.typing[peerId] ?: 0L) > now - 5000

    DisposableEffect(peerId) {
        store.activeChat = peerId
        onDispose { store.activeChat = null; recorder.cancel(); AudioPlayer.stop() }
    }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    LaunchedEffect(allMsgs.size, store.appForeground) {
        if (store.appForeground) {
            store.clearUnread(peerId)
            Notifier.cancel(ctx, peerId)
            node.markRead(peerId, allMsgs.filter { !it.outgoing && it.status < MsgStatus.READ }.map { it.id })
        }
        if (allMsgs.isNotEmpty() && !searchMode) listState.animateScrollToItem(0)
    }
    LaunchedEffect(text.text) {
        val n = System.currentTimeMillis()
        if (text.text.isNotBlank() && editing == null && n - lastTypingSent > 3000) { lastTypingSent = n; node.typing(peerId) }
    }
    LaunchedEffect(recording) { while (recording) { recElapsed = System.currentTimeMillis() - recStart; delay(200) } }

    val callPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.RECORD_AUDIO] != true) { toast(ctx, s["mic_permission"]); return@rememberLauncherForActivityResult }
        val withVideo = pendingVideoCall && res[Manifest.permission.CAMERA] == true
        calls.startCall(peerId, withVideo)?.let { toast(ctx, s[it]) }
    }
    fun call(video: Boolean) {
        pendingVideoCall = video
        val need = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (video) need += Manifest.permission.CAMERA
        callPermissions.launch(need.toTypedArray())
    }

    fun beginRecording() {
        if (recorder.start()) { recStart = System.currentTimeMillis(); recElapsed = 0; recording = true }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginRecording() else toast(ctx, s["mic_permission"])
    }
    fun startRecording() {
        AudioPlayer.stop()
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginRecording()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    /** Забрать id ответа и сбросить панель ответа. */
    fun takeReply(): String? { val r = replyTo?.id; replyTo = null; return r }

    fun sendFile(f: File, kind: MsgKind, ext: String) {
        if (f.length() > P2PNode.MAX_MEDIA) { toast(ctx, s["file_too_large"]); f.delete(); return }
        val name = store.saveMedia(f.readBytes(), ext)
        f.delete()
        node.send(peerId, kind, "", name, replyTo = takeReply())
    }

    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val f = pendingVideoPath?.let { File(it) }
        pendingVideoPath = null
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
            videoLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            pendingVideoPath = null; toast(ctx, s["no_camera_app"])
        } catch (e: Exception) {
            // SecurityException и прочее: не роняем приложение, а показываем причину
            pendingVideoPath = null; toast(ctx, s["camera_failed"] + ": " + (e.message ?: e.javaClass.simpleName))
        }
    }

    /**
     * Android запрещает открывать системную камеру приложению, которое объявило разрешение CAMERA
     * (оно нужно нам для видеозвонков), но ещё не получило его — иначе SecurityException и вылет.
     * Поэтому сначала спрашиваем камеру (и микрофон — для звука в видео).
     */
    val videoPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.CAMERA] == true) launchVideoCamera() else toast(ctx, s["camera_permission"])
    }
    fun recordVideo() {
        AudioPlayer.stop()
        val need = listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            .filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) launchVideoCamera() else videoPermissions.launch(need.toTypedArray())
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val reply = takeReply()
            scope.launch {
                val name = withContext(Dispatchers.IO) { Images.compressPhoto(ctx, uri)?.let { store.saveMedia(it, "jpg") } }
                if (name == null) toast(ctx, s["photo_failed"]) else node.send(peerId, MsgKind.PHOTO, "", name, replyTo = reply)
            }
        }
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val reply = takeReply()
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    val display = (Images.displayName(ctx, uri) ?: "file").replace('/', '_').take(120)
                    val bytes = Images.readLimited(ctx, uri, P2PNode.MAX_MEDIA) ?: return@withContext null
                    display to store.saveMedia(bytes, display.substringAfterLast('.', "bin"))
                }
                if (result == null) toast(ctx, s["file_too_large"])
                else node.send(peerId, MsgKind.FILE, "", result.second, fileName = result.first, replyTo = reply)
            }
        }
    }

    fun insert(str: String) {
        val sel = text.selection
        val nt = text.text.replaceRange(sel.min, sel.max, str)
        text = TextFieldValue(nt, TextRange(sel.min + str.length))
    }

    fun sendText() {
        val body = text.text.trim()
        if (body.isEmpty()) return
        val e = editing
        if (e != null) { node.edit(peerId, e.id, body); editing = null }
        else node.send(peerId, MsgKind.TEXT, body, replyTo = takeReply())
        text = TextFieldValue("")
    }

    Box(Modifier.fillMaxSize().background(Color(t.chatBg))) {
        val wp = app.themes.wallpaperFile()
        if (wp != null) {
            val img = remember(wp.absolutePath) { Images.load(wp, 1920) }
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = app.themes.wallpaperDim)))
        }
        Column(Modifier.fillMaxSize()) {
            TgTopBar(
                title = peerName + if (peer?.verified == true) " ✔" else "",
                subtitle = when {
                    isTyping && isGroup -> (store.typingWho[peerId] ?: "") + " " + s["typing"]
                    isTyping -> s["typing"]
                    isGroup -> s["members_count"] + ": " + (group?.members?.size ?: 0)
                    online -> s["online"]
                    else -> s["offline"]
                } + if ((group?.disappearSec ?: peer?.disappearSec ?: 0) > 0) "  ⏱" else "",
                onBack = { nav.back() },
                leading = {
                    Box(Modifier.clickable { if (isGroup) nav.go(Screen.GroupInfo(peerId)) else showInfo = true }) {
                        Avatar(peerName, peerId, 38.dp)
                    }
                },
                actions = {
                    if (searchMode) IconButton(onClick = { searchMode = false; query = "" }) {
                        Icon(Ic.Close, null, tint = Color.White)
                    }
                    if (keyWarning != null) IconButton(onClick = { showInfo = true }) {
                        Icon(Ic.Warning, null, tint = Color(0xFFFFC107))
                    }
                    if (!isGroup) IconButton(onClick = { call(false) }) { Icon(Ic.Call, s["audio_call"], tint = Color.White) }
                    Box {
                        IconButton(onClick = { chatMenu = true }) { Icon(Ic.MoreVert, null, tint = Color.White) }
                        DropdownMenu(expanded = chatMenu, onDismissRequest = { chatMenu = false }) {
                            if (!isGroup) DropdownMenuItem(text = { Text(s["video_call"]) }, leadingIcon = { Icon(Ic.Videocam, null) },
                                onClick = { chatMenu = false; call(true) })
                            DropdownMenuItem(text = { Text(s["search_in_chat"]) }, leadingIcon = { Icon(Ic.Search, null) },
                                onClick = { chatMenu = false; searchMode = true; query = "" })
                            DropdownMenuItem(text = { Text(s["disappearing"]) }, leadingIcon = { Icon(Ic.Timer, null) },
                                onClick = { chatMenu = false; showTimer = true })
                            if (isGroup) DropdownMenuItem(text = { Text(s["group_info"]) }, leadingIcon = { Icon(Ic.Group, null) },
                                onClick = { chatMenu = false; nav.go(Screen.GroupInfo(peerId)) })
                            else DropdownMenuItem(text = { Text(s["safety_code"]) }, leadingIcon = { Icon(Ic.Lock, null) },
                                onClick = { chatMenu = false; showInfo = true })
                        }
                    }
                }
            )
            if (searchMode) OutlinedTextField(
                query, { query = it }, singleLine = true, placeholder = { Text(s["search_in_chat"]) },
                modifier = Modifier.fillMaxWidth().background(Color(t.background)).padding(8.dp)
            )
            if (keyWarning != null) Surface(color = Color(0xFFB71C1C)) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(s["key_changed"], color = Color.White, fontSize = 14.sp)
                    TextButton(onClick = { store.acceptNewKey(peerId); node.reconnect(peerId) }) {
                        Text(s["accept_key"], color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
            ) {
                items(msgs.asReversed(), key = { it.id }) { m ->
                    MessageBubble(m, nameOf, showSender = isGroup, onLongClick = { menuFor = m }, onOpenPhoto = { viewer = it })
                }
            }

            // Панель ответа / редактирования
            val bar = editing ?: replyTo
            if (bar != null) Surface(color = Color(t.background)) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (editing != null) Ic.Edit else Ic.Reply, null, tint = Color(t.accent))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.width(2.dp).height(34.dp).background(Color(t.accent)))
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
            }

            if (group?.left == true) {
                Surface(color = Color(t.background)) {
                    Text(s["group_left"], color = Color(t.secondary), modifier = Modifier.fillMaxWidth().padding(16.dp))
                }
            } else if (recording) {
                Surface(color = Color(t.background)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFE53935)))
                        Spacer(Modifier.width(8.dp))
                        Text(formatDuration(recElapsed), color = Color(t.text), fontFamily = FontFamily.Monospace)
                        Spacer(Modifier.width(12.dp))
                        Text(s["recording"], color = Color(t.secondary), modifier = Modifier.weight(1f))
                        IconButton(onClick = { recorder.cancel(); recording = false }) { Icon(Ic.Close, null, tint = Color(t.secondary)) }
                        IconButton(onClick = {
                            val elapsed = recElapsed
                            val f = recorder.stop()
                            recording = false
                            if (f != null) { if (elapsed > 700) sendFile(f, MsgKind.VOICE, "m4a") else f.delete() }
                        }) { Icon(Ic.Send, null, tint = Color(t.accent)) }
                    }
                }
            } else {
                Surface(color = Color(t.background), shape = RoundedCornerShape(26.dp), shadowElevation = 3.dp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            panel = !panel
                            if (panel) keyboard?.hide() else keyboard?.show()
                        }) {
                            Icon(if (panel) Ic.Keyboard else Ic.EmojiEmotions, null, tint = Color(t.secondary))
                        }
                        TextField(
                            value = text,
                            onValueChange = { text = it },
                            placeholder = { Text(s["message_hint"]) },
                            maxLines = 5,
                            modifier = Modifier.weight(1f),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                                focusedTextColor = Color(t.text), unfocusedTextColor = Color(t.text),
                                cursorColor = Color(t.accent)
                            )
                        )
                        if (text.text.isBlank() && editing == null) {
                            Box {
                                IconButton(onClick = { attachMenu = true }) { Icon(Ic.AttachFile, s["attach"], tint = Color(t.secondary)) }
                                DropdownMenu(expanded = attachMenu, onDismissRequest = { attachMenu = false }) {
                                    DropdownMenuItem(text = { Text(s["photo"]) }, leadingIcon = { Icon(Ic.Photo, null) }, onClick = {
                                        attachMenu = false
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    })
                                    DropdownMenuItem(text = { Text(s["file"]) }, leadingIcon = { Icon(Ic.InsertDriveFile, null) }, onClick = {
                                        attachMenu = false
                                        filePicker.launch("*/*")
                                    })
                                }
                            }
                            IconButton(onClick = { recordVideo() }) { Icon(Ic.Videocam, null, tint = Color(t.secondary)) }
                            IconButton(onClick = { startRecording() }) { Icon(Ic.Mic, null, tint = Color(t.secondary)) }
                        } else {
                            IconButton(onClick = { sendText() }) { Icon(Ic.Send, null, tint = Color(t.accent)) }
                        }
                    }
                }
            }

            if (panel) EmojiStickerPanel(
                onEmoji = { insert(it) },
                onSticker = { file ->
                    val src = store.media(file)
                    if (src.exists()) node.send(peerId, MsgKind.STICKER, "",
                        store.saveMedia(src.readBytes(), file.substringAfterLast('.', "webp")), replyTo = takeReply())
                },
                onCreateEmoji = { nav.go(Screen.Creator(sticker = false, packId = null)) },
                onManageStickers = { nav.go(Screen.StickerManager) }
            )
        }
    }

    viewer?.let { f -> PhotoViewer(f) { viewer = null } }

    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text(s["ok"]) } },
            title = { Text(s["safety_code"]) },
            text = {
                Column {
                    val ik = peer?.identityKey
                    if (ik != null) {
                        Text(Identity.safetyCode(app.identity.publicKey, P2PNode.unb64(ik)),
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

    menuFor?.let { m ->
        if (m.kind == MsgKind.CALL) {
            AlertDialog(
                onDismissRequest = { menuFor = null }, confirmButton = {},
                dismissButton = { TextButton(onClick = { menuFor = null }) { Text(s["cancel"]) } },
                text = {
                    Column {
                        TextButton(onClick = { menuFor = null; call(m.text.startsWith("1")) }) { Text(s["call_back"]) }
                        TextButton(onClick = { store.deleteMessage(m.id); menuFor = null }) { Text(s["delete_for_me"], color = Color(0xFFE53935)) }
                    }
                }
            )
            return@let
        }
        val mine = m.reactions[store.myId]
        AlertDialog(
            onDismissRequest = { menuFor = null },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { menuFor = null }) { Text(s["cancel"]) } },
            text = {
                Column {
                    if (isGroup && m.outgoing) {
                        val total = ((group?.members?.size ?: 1) - 1).coerceAtLeast(0)
                        val got = (total - m.pendingTo.size).coerceAtLeast(0)
                        Text(s["delivered_of"] + ": " + got + " / " + total, color = Color(t.secondary), fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        QUICK_REACTIONS.forEach { e ->
                            Box(
                                Modifier.size(40.dp).clip(CircleShape)
                                    .background(if (mine == e) Color(t.accent).copy(alpha = 0.3f) else Color.Transparent)
                                    .clickable { node.react(peerId, m.id, if (mine == e) null else e); menuFor = null },
                                contentAlignment = Alignment.Center
                            ) { Text(e, fontSize = 24.sp) }
                        }
                    }
                    TextButton(onClick = { replyTo = m; editing = null; menuFor = null }) { Text(s["reply"]) }
                    if (m.kind == MsgKind.TEXT) TextButton(onClick = { copyToClipboard(ctx, m.text); toast(ctx, s["copied"]); menuFor = null }) { Text(s["copy"]) }
                    if (m.kind == MsgKind.TEXT && m.outgoing) TextButton(onClick = {
                        editing = m; replyTo = null
                        text = TextFieldValue(m.text, TextRange(m.text.length))
                        menuFor = null
                    }) { Text(s["edit_msg"]) }
                    val f = m.file
                    if (f != null && m.kind in setOf(MsgKind.PHOTO, MsgKind.FILE, MsgKind.VIDEO, MsgKind.VOICE)) {
                        TextButton(onClick = { openMedia(ctx, store.media(f), m.fileName, share = true); menuFor = null }) { Text(s["share"]) }
                    }
                    if (m.kind == MsgKind.STICKER && f != null) TextButton(onClick = {
                        store.saveReceivedSticker(f, s["saved_stickers"]); toast(ctx, s["sticker_saved"]); menuFor = null
                    }) { Text(s["save_sticker"]) }
                    TextButton(onClick = { store.deleteMessage(m.id); menuFor = null }) { Text(s["delete_for_me"], color = Color(0xFFE53935)) }
                    if (!isGroup || m.outgoing) TextButton(onClick = { node.deleteForAll(peerId, m.id); menuFor = null }) { Text(s["delete_for_all"], color = Color(0xFFE53935)) }
                }
            }
        )
    }
}

@Composable
private fun ReplyQuote(replyId: String, nameOf: (ChatMessage) -> String) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val app = IllusionApp.instance
    val orig = app.store.message(replyId)
    Row(Modifier.padding(bottom = 4.dp).clip(RoundedCornerShape(6.dp)).background(Color(t.accent).copy(alpha = 0.12f))) {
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
            val noto = if (NotoEmoji.volumetric) NotoEmoji.byText[e] else null
            Row(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(t.accent).copy(alpha = 0.18f))
                .padding(horizontal = 6.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                if (noto != null) NotoStatic(noto, 17.dp) else Text(e, fontSize = 14.sp, color = Color(t.text))
                if (n > 1) Text(" $n", fontSize = 13.sp, color = Color(t.text))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubble(m: ChatMessage, nameOf: (ChatMessage) -> String, showSender: Boolean,
                  onLongClick: () -> Unit, onOpenPhoto: (File) -> Unit) {
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val store = IllusionApp.instance.store
    val align = if (m.outgoing) Alignment.End else Alignment.Start
    val shape = if (m.outgoing) RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp) else RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)
    val bubbleColor = Color(if (m.outgoing) t.bubbleOut else t.bubbleIn)
    val file = m.file?.let { store.media(it) }
    val click: () -> Unit = when {
        m.kind == MsgKind.PHOTO && file != null -> ({ onOpenPhoto(file) })
        m.kind == MsgKind.FILE && file != null -> ({ openMedia(ctx, file, m.fileName, share = false) })
        else -> ({})
    }
    val mod = Modifier.widthIn(max = 300.dp).combinedClickable(onClick = click, onLongClick = onLongClick)
    val s = LocalStrings.current

    if (m.kind == MsgKind.CALL) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(IllusionApp.instance.node.callLabel(m, s) + "  " + formatTime(m.ts), color = Color.White, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.35f))
                    .combinedClickable(onClick = {}, onLongClick = onLongClick).padding(horizontal = 12.dp, vertical = 4.dp))
        }
        return
    }
    val senderLabel: @Composable () -> Unit = {
        if (showSender && !m.outgoing) Text(nameOf(m), color = avatarColor(m.sender ?: ""), fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp, maxLines = 1)
    }

    val bigEmoji = if (m.kind == MsgKind.TEXT) remember(m.text, store.emojis.size, NotoEmoji.volumetric, NotoEmoji.own) {
        NotoEmoji.bigEmojiTokens(m.text, store.emojis.map { it.code }.toSet())
    } else null

    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalAlignment = align) {
        if (bigEmoji != null) Column(mod, horizontalAlignment = align) {
            senderLabel()
            m.replyTo?.let { ReplyQuote(it, nameOf) }
            BigEmojiRow(bigEmoji)
            Reactions(m)
            MetaRow(m, pill = true)
        } else when (m.kind) {
            MsgKind.STICKER -> Column(mod, horizontalAlignment = align) {
                senderLabel()
                m.replyTo?.let { ReplyQuote(it, nameOf) }
                if (file != null) StickerImage(file, Modifier.size(170.dp)) else Text("🖼", fontSize = 64.sp)
                Reactions(m)
                MetaRow(m, pill = true)
            }
            MsgKind.VIDEO -> Column(mod, horizontalAlignment = align) {
                senderLabel()
                m.replyTo?.let { ReplyQuote(it, nameOf) }
                file?.let { VideoCircle(it) }
                Reactions(m)
                MetaRow(m, pill = true)
            }
            else -> Surface(mod, shape = shape, color = bubbleColor, shadowElevation = 0.5.dp) {
                Column(Modifier.padding(horizontal = if (m.kind == MsgKind.PHOTO) 4.dp else 10.dp, vertical = if (m.kind == MsgKind.PHOTO) 4.dp else 6.dp),
                    horizontalAlignment = Alignment.End) {
                    Box(Modifier.align(Alignment.Start).padding(horizontal = if (m.kind == MsgKind.PHOTO) 6.dp else 0.dp)) { senderLabel() }
                    m.replyTo?.let { Box(Modifier.align(Alignment.Start)) { ReplyQuote(it, nameOf) } }
                    when (m.kind) {
                        MsgKind.TEXT -> Box(Modifier.align(Alignment.Start)) { EmojiText(m.text, Color(t.text)) }
                        MsgKind.PHOTO -> {
                            val img = remember(m.file) { file?.let { Images.load(it, 1024) } }
                            if (img != null) Image(img, null,
                                Modifier.widthIn(max = 280.dp).heightIn(max = 340.dp).clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit)
                            else Text("📷", fontSize = 48.sp)
                        }
                        MsgKind.FILE -> Row(Modifier.align(Alignment.Start).widthIn(min = 180.dp), verticalAlignment = Alignment.CenterVertically) {
                            FileIconBox(Color(t.accent)) { Icon(Ic.InsertDriveFile, null, tint = Color.White) }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(m.fileName ?: "file", color = Color(t.text), fontWeight = FontWeight.SemiBold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(Images.humanSize(file?.length() ?: 0), color = Color(t.secondary), fontSize = 12.sp)
                            }
                        }
                        else -> file?.let { VoiceBubble(it) }
                    }
                    Box(Modifier.align(Alignment.Start)) { Reactions(m) }
                    Box(Modifier.padding(horizontal = if (m.kind == MsgKind.PHOTO) 6.dp else 0.dp)) { MetaRow(m, pill = false) }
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
        if (m.expiresAt > 0) Text("⏱ ", fontSize = 10.sp, color = color)
        if (m.edited) Text(s["edited"] + " ", fontSize = 11.sp, color = color)
        Text(formatTime(m.ts), fontSize = 11.sp, color = color)
        if (m.outgoing) {
            Spacer(Modifier.width(3.dp))
            Text(
                when (m.status) { MsgStatus.PENDING -> "🕓"; MsgStatus.SENT -> "✓"; else -> "✓✓" },
                fontSize = 11.sp,
                color = if (pill) Color.White else if (m.status >= MsgStatus.READ) Color(t.accent) else Color(t.secondary)
            )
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
                val img = remember(code) { emojiMap[code]?.let { Images.load(store.media(it.file), 128) } }
                if (img != null) Image(img, code, Modifier.fillMaxSize())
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
                val img = remember(code, e?.file) { e?.let { Images.load(store.media(it.file), 256) } }
                if (img != null) Image(img, code, Modifier.size(size)) else Text(tok, fontSize = 40.sp)
            }
        }
    }
}

@Composable
fun VoiceBubble(file: File) {
    val t = LocalAppTheme.current
    val playing = AudioPlayer.current == file.absolutePath
    var progress by remember { mutableFloatStateOf(0f) }
    val duration = remember(file) { Images.durationMs(file) }
    val bars = remember(file) { val r = Random(file.name.hashCode()); List(32) { 0.25f + r.nextFloat() * 0.75f } }
    LaunchedEffect(playing) {
        if (playing) while (true) { progress = AudioPlayer.position(); delay(100) } else progress = 0f
    }
    Row(Modifier.width(230.dp), verticalAlignment = Alignment.CenterVertically) {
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
            Text(formatDuration(if (playing) (duration * progress).toLong() else duration), fontSize = 12.sp, color = Color(t.secondary))
        }
    }
}

/** «Кружочек» как в Telegram. */
@Composable
fun VideoCircle(file: File) {
    var playing by remember { mutableStateOf(false) }
    val thumb = remember(file) { Images.videoThumb(file) }
    Box(
        Modifier.size(220.dp).clip(CircleShape).background(Color.Black).clickable { playing = !playing },
        contentAlignment = Alignment.Center
    ) {
        if (playing) {
            val player = remember { MediaPlayer() }
            DisposableEffect(player) { onDispose { runCatching { player.release() } } }
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                TextureView(c).apply {
                    val view = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            try {
                                player.setDataSource(file.absolutePath)
                                player.setSurface(android.view.Surface(st))
                                player.setOnVideoSizeChangedListener { _, vw, vh -> centerCrop(view, vw, vh) }
                                player.setOnCompletionListener { playing = false }
                                player.prepare()
                                player.start()
                            } catch (e: Exception) { playing = false }
                        }
                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    }
                }
            })
        } else {
            if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                Icon(Ic.PlayArrow, null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
        }
    }
}

private fun centerCrop(v: TextureView, vw: Int, vh: Int) {
    if (vw <= 0 || vh <= 0 || v.width == 0 || v.height == 0) return
    val viewW = v.width.toFloat()
    val viewH = v.height.toFloat()
    val scale = maxOf(viewW / vw, viewH / vh)
    v.setTransform(Matrix().apply { setScale(vw * scale / viewW, vh * scale / viewH, viewW / 2f, viewH / 2f) })
}

/** Панель: стандартные эмодзи / мои смайлики / стикеры. */
@Composable
fun EmojiStickerPanel(
    onEmoji: (String) -> Unit,
    onSticker: (String) -> Unit,
    onCreateEmoji: () -> Unit,
    onManageStickers: () -> Unit
) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var tab by remember { mutableIntStateOf(0) }
    var packIdx by remember { mutableIntStateOf(0) }

    Column(Modifier.fillMaxWidth().height(300.dp).background(Color(t.background))) {
        ScrollableTabRow(selectedTabIndex = tab, containerColor = Color(t.background), contentColor = Color(t.accent), edgePadding = 8.dp) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(s["standard"]) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(s["my_emoji"]) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(s["stickers"]) })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text(s["own_emoji_tab"]) })
        }
        when (tab) {
            0 -> LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.fillMaxSize()) {
                gridItems(STANDARD_EMOJI) { e ->
                    val noto = if (NotoEmoji.volumetric) NotoEmoji.byText[e] else null
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onEmoji(e) }, contentAlignment = Alignment.Center) {
                        if (noto != null) NotoStatic(noto, 32.dp) else Text(e, fontSize = 26.sp)
                    }
                }
            }
            1 -> LazyVerticalGrid(GridCells.Adaptive(56.dp), Modifier.fillMaxSize().padding(4.dp)) {
                item { AddTile(56.dp, onCreateEmoji) }
                gridItems(store.emojis.toList(), key = { it.code }) { e ->
                    val img = remember(e.file) { Images.load(store.media(e.file), 128) }
                    Column(Modifier.clickable { onEmoji(":${e.code}: ") }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (img != null) Image(img, e.code, Modifier.size(36.dp))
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
                    gridItems(pack.stickers, key = { it.id }) { st ->
                        Box(Modifier.size(84.dp).clickable { onSticker(st.file) }.padding(6.dp)) {
                            StickerImage(store.media(st.file), Modifier.fillMaxSize(), 256)
                        }
                    }
                }
            }
            // Свои анимированные «Иллюзия» — двигаются прямо в панели, как в Telegram
            else -> LazyVerticalGrid(GridCells.Adaptive(62.dp), Modifier.fillMaxSize().padding(4.dp)) {
                gridItems(NotoEmoji.ownList, key = { it.cp }) { e ->
                    Box(Modifier.size(62.dp).clip(RoundedCornerShape(14.dp)).clickable { onEmoji(e.emoji) },
                        contentAlignment = Alignment.Center) {
                        NotoAnimated(e, 46.dp, forceOwn = true)
                    }
                }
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
