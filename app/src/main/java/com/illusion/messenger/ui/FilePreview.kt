package com.illusion.messenger.ui

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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
                val dur by produceState(0L, file.absolutePath) { value = withContext(Dispatchers.IO) { Images.durationMs(file) } }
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
        // Видео уже само себя показывает (превью с длительностью) — название файла под ним
        // избыточно и просто занимает место, в отличие от файлов других типов без превью контента.
        if (kind != FileKind.VIDEO) {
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
                    FileKind.AUDIO -> {
                        val t = LocalAppTheme.current
                        Box(Modifier.padding(24.dp).clip(RoundedCornerShape(20.dp)).background(Color(t.bubbleIn)).padding(16.dp)) { VoiceBubble(file) }
                    }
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
    var failed by remember(file.absolutePath) { mutableStateOf(false) }
    val controller = remember(file.absolutePath) { VideoPlaybackController() }
    if (failed) {
        NoPreview(file.name)
        return
    }
    Box(Modifier.fillMaxSize()) {
        SafeVideoSurface(
            file = file,
            modifier = Modifier.fillMaxSize().clickable { playing = !playing },
            looping = false,
            muted = false,
            playing = playing,
            speed = speed,
            controller = controller,
            onPrepared = { dur -> durationMs = dur },
            onProgress = { pos, dur ->
                durationMs = dur
                if (!seeking && dur > 0) progress = (pos.toFloat() / dur).coerceIn(0f, 1f)
            },
            onCompletion = { playing = false; progress = 0f },
            onError = { playing = false; failed = true }
        )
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
                    if (durationMs > 0) controller.seekTo((progress * durationMs).toInt())
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private class LazyPdfRenderer(file: File) : java.io.Closeable {
    private val exec = Executors.newSingleThreadExecutor()
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    val pageCount: Int get() = renderer.pageCount

    suspend fun renderPage(index: Int, widthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            exec.submit<ImageBitmap?> {
                renderer.openPage(index).use { p ->
                    val h = (widthPx.toFloat() * p.height / p.width.coerceAtLeast(1)).toInt().coerceIn(1, widthPx * 3)
                    val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp.asImageBitmap()
                }
            }.get()
        }.getOrNull()
    }

    override fun close() {
        runCatching {
            exec.submit {
                runCatching { renderer.close() }
                runCatching { fd.close() }
            }.get(2, TimeUnit.SECONDS)
        }
        exec.shutdownNow()
    }
}

@Composable
private fun PdfPages(file: File) {
    val s = LocalStrings.current
    val pdf = remember(file.absolutePath) { runCatching { LazyPdfRenderer(file) }.getOrNull() }
    if (pdf == null || pdf.pageCount <= 0) {
        DisposableEffect(pdf) { onDispose { pdf?.close() } }
        NoPreview(file.name)
        return
    }
    DisposableEffect(pdf) { onDispose { pdf.close() } }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(pdf.pageCount, key = { it }) { pageIdx ->
            val bmp by produceState<ImageBitmap?>(null, pdf, pageIdx) {
                value = pdf.renderPage(pageIdx, 768)
            }
            val img = bmp
            if (img != null) {
                Image(img, null, Modifier.fillMaxWidth().padding(horizontal = 8.dp), contentScale = ContentScale.FillWidth)
            } else {
                Box(Modifier.fillMaxWidth().height(240.dp).padding(horizontal = 8.dp).background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center) {
                    Text("${s["please_wait"]} (${pageIdx + 1}/${pdf.pageCount})", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
            }
        }
    }
}


@Composable
fun SendFileDialog(file: File, name: String, initialTtlSec: Int = 0, onSend: (ttlSec: Int) -> Unit, onCancel: () -> Unit) {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var ttl by remember { mutableStateOf(if (initialTtlSec in FILE_TIMER_OPTIONS.map { it.first }) initialTtlSec else 0) }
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

/** Общий диалог отправки сразу нескольких файлов одной пачкой (один таймер на всю пачку).
 *  Для одного файла показывает тот же крупный предпросмотр, что и раньше.
 *  Для нескольких — карусель: свайп между файлами, счётчик «N / M», точки-индикаторы,
 *  лента миниатюр снизу (тап — перейти к файлу), тап по самому файлу — просмотр на весь экран. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SendFilesDialog(files: List<Pair<File, String>>, initialTtlSec: Int = 0, onSend: (ttlSec: Int) -> Unit, onCancel: () -> Unit) {
    if (files.size == 1) {
        SendFileDialog(files[0].first, files[0].second, initialTtlSec, onSend, onCancel)
        return
    }
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var ttl by remember { mutableStateOf(if (initialTtlSec in FILE_TIMER_OPTIONS.map { it.first }) initialTtlSec else 0) }
    val pager = rememberPagerState(pageCount = { files.size })
    val pagerScope = rememberCoroutineScope()
    var viewing by remember { mutableStateOf<Pair<File, String>?>(null) }
    viewing?.let { (vf, vn) -> FileViewer(vf, vn) { viewing = null } }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(s["file_send_title"] + " (" + files.size + ")") },
        text = {
            Column {
                Box(Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pager,
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth().height(300.dp)
                    ) { page ->
                        val (f, name) = files[page]
                        // Соседние карточки чуть меньше и бледнее — ощущение «колоды» при листании.
                        val off = kotlin.math.abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxSize()
                            .graphicsLayer { val k = 1f - 0.08f * off; scaleX = k; scaleY = k; alpha = 1f - 0.4f * off }
                            .clip(RoundedCornerShape(16.dp)).background(Color(t.bubbleOut))
                            .clickable { viewing = f to name }
                            .padding(10.dp), contentAlignment = Alignment.Center) {
                            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                                FileBubbleContent(f, name)
                                Spacer(Modifier.height(4.dp))
                                Text(name, color = Color(t.secondary), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    // Счётчик «текущий / всего» поверх карусели
                    Text("${pager.currentPage + 1} / ${files.size}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                Spacer(Modifier.height(8.dp))
                // Точки-индикаторы: активная — вытянутая «таблетка» акцентного цвета.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    val maxDots = minOf(files.size, 12)
                    repeat(maxDots) { i ->
                        val active = i == pager.currentPage.coerceAtMost(maxDots - 1)
                        val w by androidx.compose.animation.core.animateDpAsState(if (active) 18.dp else 6.dp, label = "dot")
                        Box(Modifier.padding(horizontal = 2.dp).height(6.dp).width(w).clip(CircleShape)
                            .background(if (active) Color(t.accent) else Color(t.secondary).copy(alpha = 0.4f)))
                    }
                }
                Spacer(Modifier.height(8.dp))
                // Лента миниатюр: тап по миниатюре — плавный переход к этому файлу.
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    files.forEachIndexed { i, (f, name) ->
                        val sel = i == pager.currentPage
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp))
                            .background(kindColor(fileKind(name), t.accent))
                            .then(if (sel) Modifier.border(2.dp, Color(t.accent), RoundedCornerShape(10.dp)) else Modifier)
                            .clickable { pagerScope.launch { pager.animateScrollToPage(i) } },
                            contentAlignment = Alignment.Center) {
                            val kind = fileKind(name)
                            val thumb = if (kind == FileKind.IMAGE) remember(f.absolutePath) { Images.load(f, 160) } else null
                            if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Text(name.substringAfterLast('.', "").uppercase().take(4).ifEmpty { "FILE" },
                                color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(s["disappearing_file"], color = Color(t.secondary), fontSize = 13.sp)
                Column {
                    FILE_TIMER_OPTIONS.forEach { (sec, label) ->
                        Row(Modifier.fillMaxWidth().clickable { ttl = sec }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = ttl == sec, onClick = { ttl = sec })
                            Text(s[label], fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSend(ttl) }) { Text(s["send"] + " (" + files.size + ")") } },
        dismissButton = { TextButton(onClick = onCancel) { Text(s["cancel"]) } }
    )
}

/** Предпросмотр одного или сразу нескольких фото перед отправкой: слайд-шоу (листание свайпом,
 *  точки-индикаторы, лента миниатюр, тап — на весь экран) и общая подпись к фото.
 *  Подпись прикладывается к первому фото пачки. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SendPhotosDialog(photos: List<File>, onSend: (caption: String) -> Unit, onCancel: () -> Unit) {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var caption by remember { mutableStateOf("") }
    val pager = rememberPagerState(pageCount = { photos.size })
    val pagerScope = rememberCoroutineScope()
    var viewing by remember { mutableStateOf<File?>(null) }
    viewing?.let { vf -> PhotoViewer(vf) { viewing = null } }
    val many = photos.size > 1
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(s["photo_send_title"] + if (many) " (" + photos.size + ")" else "") },
        text = {
            Column {
                Box(Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pager,
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth().height(300.dp)
                    ) { page ->
                        val f = photos[page]
                        val off = kotlin.math.abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        val img by produceState<ImageBitmap?>(null, f.absolutePath) {
                            value = withContext(Dispatchers.IO) { Images.load(f, 1280) }
                        }
                        Box(Modifier.fillMaxSize()
                            .graphicsLayer { val k = 1f - 0.08f * off; scaleX = k; scaleY = k; alpha = 1f - 0.4f * off }
                            .clip(RoundedCornerShape(16.dp)).background(Color.Black)
                            .clickable { viewing = f },
                            contentAlignment = Alignment.Center) {
                            val im = img
                            if (im != null) Image(im, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Color(t.accent))
                        }
                    }
                    if (many) Text("${pager.currentPage + 1} / ${photos.size}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                if (many) {
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        val maxDots = minOf(photos.size, 12)
                        repeat(maxDots) { i ->
                            val active = i == pager.currentPage.coerceAtMost(maxDots - 1)
                            val w by androidx.compose.animation.core.animateDpAsState(if (active) 18.dp else 6.dp, label = "photoDot")
                            Box(Modifier.padding(horizontal = 2.dp).height(6.dp).width(w).clip(CircleShape)
                                .background(if (active) Color(t.accent) else Color(t.secondary).copy(alpha = 0.4f)))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        photos.forEachIndexed { i, f ->
                            val sel = i == pager.currentPage
                            Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color(t.bubbleIn))
                                .then(if (sel) Modifier.border(2.dp, Color(t.accent), RoundedCornerShape(10.dp)) else Modifier)
                                .clickable { pagerScope.launch { pager.animateScrollToPage(i) } }) {
                                val thumb by produceState<ImageBitmap?>(null, f.absolutePath) {
                                    value = withContext(Dispatchers.IO) { Images.load(f, 160) }
                                }
                                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(4000) },
                    placeholder = { Text(s["photo_caption_hint"]) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSend(caption.trim()) }) { Text(s["send"] + if (many) " (" + photos.size + ")" else "") } },
        dismissButton = { TextButton(onClick = onCancel) { Text(s["cancel"]) } }
    )
}
