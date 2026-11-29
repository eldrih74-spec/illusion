package com.illusion.messenger.ui

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.os.ParcelFileDescriptor
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.Images
import com.illusion.messenger.media.PlaybackSpeed
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.ui.icons.Ic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Вид файла по расширению: от него зависит превью и просмотрщик. */
enum class FileKind { IMAGE, VIDEO, AUDIO, PDF, TEXT, ARCHIVE, OTHER }

private val TEXT_EXT = setOf("txt", "md", "log", "json", "xml", "csv", "kt", "java", "py", "js", "ts", "html", "htm", "css",
    "yaml", "yml", "ini", "conf", "cfg", "sh", "bat", "ps1", "gradle", "kts", "sql", "srt", "properties")

fun fileKind(name: String?): FileKind = when ((name ?: "").substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif" -> FileKind.IMAGE
    "mp4", "mkv", "webm", "3gp", "mov", "avi" -> FileKind.VIDEO
    "mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "flac", "amr" -> FileKind.AUDIO
    "pdf" -> FileKind.PDF
    "zip", "rar", "7z", "tar", "gz", "apk" -> FileKind.ARCHIVE
    in TEXT_EXT -> FileKind.TEXT
    else -> FileKind.OTHER
}

/** Цвет плашки по расширению — как в Telegram (PDF красный, архивы оранжевые…). */
private fun kindColor(k: FileKind, accent: Int): Color = when (k) {
    FileKind.PDF -> Color(0xFFE53935); FileKind.ARCHIVE -> Color(0xFFFB8C00); FileKind.AUDIO -> Color(0xFF8E24AA)
    FileKind.VIDEO -> Color(0xFF00897B); FileKind.TEXT -> Color(0xFF546E7A); else -> Color(accent)
}

/** Первая страница PDF и число страниц (в фоне). */
private fun pdfThumb(file: File, widthPx: Int): Pair<ImageBitmap, Int>? = runCatching {
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { r ->
            if (r.pageCount == 0) return null
            r.openPage(0).use { p ->
                val w = widthPx; val h = (w.toFloat() * p.height / p.width).toInt().coerceIn(1, w * 2)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); bmp.eraseColor(android.graphics.Color.WHITE)
                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bmp.asImageBitmap() to r.pageCount
            }
        }
    }
}.getOrNull()

private fun textSnippet(file: File, maxChars: Int): String? = runCatching {
    file.inputStream().use { inp ->
        val buf = ByteArray(maxChars * 2); val n = inp.read(buf).coerceAtLeast(0)
        val s = String(buf, 0, n, Charsets.UTF_8)
        if (s.count { it == '\uFFFD' || (it < ' ' && it != '\n' && it != '\r' && it != '\t') } > s.length / 20) null else s.take(maxChars)
    }
}.getOrNull()

/** Содержимое «пузыря» файла: миниатюра по виду файла, имя и размер. */
@Composable
fun FileBubbleContent(file: File?, name: String?) {
    val t = LocalAppTheme.current
    val kind = fileKind(name)
    val size = Images.humanSize(file?.length() ?: 0)
    val ext = (name ?: "").substringAfterLast('.', "").uppercase().take(4)
    Column(Modifier.widthIn(min = 200.dp, max = 270.dp)) {
        when {
            file == null || !file.exists() -> {}
            kind == FileKind.IMAGE -> {
                // GIF / animated WebP — показываем "живую" анимацию прямо в карточке файла, а не статичный кадр.
                if (file.extension.lowercase() in setOf("gif", "webp"))
                    AnimatedOrStaticImage(file, Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(12.dp)), maxPx = 720, crop = true)
                else {
                    val img = remember(file.absolutePath) { Images.load(file, 720) }
                    if (img != null) Image(img, null, Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                }
            }
            kind == FileKind.VIDEO -> {
                val dur = remember(file) { Images.durationMs(file) }
                // Видео-файл проигрывается беззвучно и по кругу прямо в карточке (как превью в Телеграм),
                // а не статичным кадром с кнопкой "play".
                Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                    InlineVideoPreview(file, Modifier.fillMaxSize())
                    if (dur > 0) Text(formatDuration(dur), color = Color.White, fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 6.dp, vertical = 1.dp))
                }
            }
            kind == FileKind.PDF -> {
                val pdf by produceState<Pair<ImageBitmap, Int>?>(null, file) { value = withContext(Dispatchers.IO) { pdfThumb(file, 540) } }
                pdf?.let { (img, pages) ->
                    Box(Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)) {
                        Image(img, null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter)
                        Text(LocalStrings.current["pdf_pages"] + ": $pages", color = Color.White, fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                }
            }
            kind == FileKind.TEXT -> {
                val snip by produceState<String?>(null, file) { value = withContext(Dispatchers.IO) { textSnippet(file, 400) } }
                snip?.let {
                    Text(it.lines().take(7).joinToString("\n"), color = Color(t.text), fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                        maxLines = 7, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(t.secondary).copy(alpha = 0.12f)).padding(8.dp))
                }
            }
            kind == FileKind.AUDIO -> VoiceBubble(file)
        }
        if (kind != FileKind.AUDIO || file == null) Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(kindColor(kind, t.accent)), contentAlignment = Alignment.Center) {
                if (ext.isNotEmpty()) Text(ext, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                else Icon(Ic.InsertDriveFile, null, tint = Color.White)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(name ?: "file", color = Color(t.text), fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(size, color = Color(t.secondary), fontSize = 12.sp)
            }
        }
    }
}

/** Просмотр файла на весь экран: фото (масштаб пальцами), видео, PDF по страницам, текст, аудио. */
@Composable
/** Полноэкранный просмотр файла. Если secure = true (например, исчезающий файл),
 *  на время показа включается FLAG_SECURE — запрет скриншотов и записи экрана. */
fun FileViewer(file: File, name: String?, secure: Boolean = false, onDismiss: () -> Unit) {
    if (secure) {
        val lock = com.illusion.messenger.IllusionApp.instance.lock
        DisposableEffect(Unit) {
            lock.pushSecureView()
            onDispose { lock.popSecureView() }
        }
    }
    val ctx = LocalContext.current
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    // Если имя файла не передано (например, из "Хлама", где у вложений нет отдельного
    // отображаемого имени), определяем тип по настоящему имени файла на диске —
    // иначе любой файл без явного "name" считался бы FileKind.OTHER и показывал "нет предпросмотра".
    val kind = fileKind(name ?: file.name)
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } != null }.getOrDefault(false)
            }
            toast(ctx, if (ok) s["file_saved"] else s["file_save_failed"])
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF101114))) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Ic.Close, null, tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(name ?: file.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Images.humanSize(file.length()), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
                IconButton(onClick = { save.launch(name ?: file.name) }) { Icon(Ic.SystemUpdate, s["file_save"], tint = Color.White) }
                IconButton(onClick = { openMedia(ctx, file, name, share = true) }) { Icon(Ic.Send, s["file_share"], tint = Color.White) }
                IconButton(onClick = { openMedia(ctx, file, name, share = false) }) { Icon(Ic.ExitToApp, s["file_open"], tint = Color.White) }
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                when (kind) {
                    FileKind.IMAGE -> ZoomImage(file)
                    FileKind.VIDEO -> VideoPlayer(file)
                    FileKind.PDF -> PdfPages(file)
                    FileKind.TEXT -> {
                        val txt by produceState<String?>(null, file) { value = withContext(Dispatchers.IO) { textSnippet(file, 200_000) } }
                        val v = txt
                        if (v == null) NoPreview(name) else
                            Text(v, color = Color(0xFFE6E6E6), fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(12.dp))
                    }
                    FileKind.AUDIO -> Box(Modifier.padding(24.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(16.dp)) { VoiceBubble(file) }
                    else -> NoPreview(name)
                }
            }
        }
    }
}

@Composable
private fun NoPreview(name: String?) {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ext = (name ?: "").substringAfterLast('.', "").uppercase().take(4)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(26.dp)).background(kindColor(fileKind(name), t.accent)), contentAlignment = Alignment.Center) {
            Text(ext.ifEmpty { "?" }, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        Text(s["no_preview"], color = Color.White.copy(alpha = 0.75f))
    }
}

@Composable
private fun ZoomImage(file: File) {
    val img = remember(file.absolutePath) { Images.load(file, 2560) }
    var scale by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(0f) }
    var oy by remember { mutableFloatStateOf(0f) }
    if (img != null) Image(img, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()
        .pointerInput(Unit) {
            detectTransformGestures { _, pan, zoom, _ ->
                scale = (scale * zoom).coerceIn(1f, 6f)
                if (scale > 1f) { ox += pan.x; oy += pan.y } else { ox = 0f; oy = 0f }
            }
        }
        .graphicsLayer { scaleX = scale; scaleY = scale; translationX = ox; translationY = oy })
}

@Composable
private fun VideoPlayer(file: File) {
    val speed = PlaybackSpeed.value
    var playing by remember { mutableStateOf(true) }
    var seeking by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableLongStateOf(0L) }
    val player = remember { MediaPlayer() }
    DisposableEffect(player) { onDispose { runCatching { player.release() } } }
    LaunchedEffect(player) {
        while (true) {
            if (!seeking) runCatching {
                if (durationMs > 0) progress = player.currentPosition.toFloat() / durationMs
            }
            delay(200)
        }
    }
    LaunchedEffect(speed) { runCatching { if (player.isPlaying || durationMs > 0) player.playbackParams = player.playbackParams.setSpeed(speed) } }
    Box(Modifier.fillMaxSize()) {
        AndroidView(modifier = Modifier.fillMaxSize().clickable {
            playing = !playing
            runCatching { if (playing) player.start() else player.pause() }
        }, factory = { c ->
            TextureView(c).apply {
                val view = this
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        try {
                            player.setDataSource(file.absolutePath)
                            player.setSurface(android.view.Surface(st))
                            player.setOnVideoSizeChangedListener { _, vw, vh -> centerCropVideo(view, vw, vh) }
                            player.setOnPreparedListener {
                                durationMs = player.duration.toLong()
                                player.start()
                                runCatching { player.playbackParams = player.playbackParams.setSpeed(speed) }
                            }
                            player.setOnCompletionListener { playing = false; progress = 0f }
                            player.prepareAsync()
                        } catch (e: Exception) { playing = false }
                    }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
            }
        })
        if (!playing) Box(
            Modifier.align(Alignment.Center).size(64.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center
        ) { Icon(Ic.PlayArrow, null, tint = Color.White, modifier = Modifier.size(40.dp)) }
        SpeedBadge(speed, modifier = Modifier.align(Alignment.TopEnd).padding(14.dp)) { PlaybackSpeed.cycle() }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
            Slider(
                value = progress.coerceIn(0f, 1f),
                onValueChange = { seeking = true; progress = it },
                onValueChangeFinished = {
                    seeking = false
                    if (durationMs > 0) runCatching { player.seekTo((progress * durationMs).toInt()) }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private fun centerCropVideo(v: TextureView, vw: Int, vh: Int) {
    if (vw <= 0 || vh <= 0 || v.width == 0 || v.height == 0) return
    val viewW = v.width.toFloat()
    val viewH = v.height.toFloat()
    val scale = maxOf(viewW / vw, viewH / vh)
    v.setTransform(Matrix().apply { setScale(vw * scale / viewW, vh * scale / viewH, viewW / 2f, viewH / 2f) })
}

@Composable
private fun PdfPages(file: File) {
    val s = LocalStrings.current
    val pages by produceState<List<ImageBitmap>?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { r ->
                        (0 until minOf(r.pageCount, 50)).map { i ->
                            r.openPage(i).use { p ->
                                val w = 1080; val h = (w.toFloat() * p.height / p.width).toInt().coerceIn(1, 3000)
                                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); bmp.eraseColor(android.graphics.Color.WHITE)
                                p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp.asImageBitmap()
                            }
                        }
                    }
                }
            }.getOrNull()
        }
    }
    val list = pages
    if (list == null) Text(s["please_wait"], color = Color.White)
    else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list.size) { i -> Image(list[i], null, Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentScale = ContentScale.FillWidth) }
    }
}


@Composable
fun SendFileDialog(file: File, name: String, initialTtlSec: Int = 0, onSend: (ttlSec: Int) -> Unit, onCancel: () -> Unit) {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    // Таймер «исчезающего файла» для этой конкретной отправки — независимо от общего таймера чата.
    // По умолчанию берём текущий таймер чата (чтобы поведение не менялось, если его не трогать),
    // но здесь его можно переопределить именно для этого файла: отправить обычный файл («выключено»)
    // или сделать его исчезающим через 3/5/10 секунд.
    var ttl by remember { mutableStateOf(if (initialTtlSec in FILE_TIMER_OPTIONS.map { it.first }) initialTtlSec else 3) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(s["file_send_title"]) },
        text = {
            Column {
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(t.bubbleOut)).padding(10.dp)) { FileBubbleContent(file, name) }
                Spacer(Modifier.height(10.dp))
                Text(s["disappearing_file"], color = Color(t.secondary), fontSize = 13.sp)
                Column {
                    // Для исчезающих файлов доступны только три коротких таймера (3/5/10 сек),
                    // без варианта "выключено" — любой файл, отправленный так, обязательно исчезнет.
                    FILE_TIMER_OPTIONS.forEach { (sec, label) ->
                        Row(Modifier.fillMaxWidth().clickable { ttl = sec }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = ttl == sec, onClick = { ttl = sec })
                            Text(s[label], fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSend(ttl) }) { Text(s["send"]) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(s["cancel"]) } }
    )
}
