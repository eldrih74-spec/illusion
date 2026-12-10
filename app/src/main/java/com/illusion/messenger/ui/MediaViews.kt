package com.illusion.messenger.ui

import androidx.compose.ui.BiasAlignment
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.webkit.MimeTypeMap
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Icon
import androidx.core.content.FileProvider
import com.illusion.messenger.media.Images
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.delay
import java.io.File

/** Статичное (JPEG/PNG) или анимированное (GIF / animated WebP, Android 9+) изображение —
 *  используется и для стикеров, и для обычных фото/файлов с анимацией (например, GIF-файл),
 *  чтобы такие файлы по-настоящему «двигались» уже в самом предпросмотре, а не только при
 *  открытии на весь экран. */
@Composable
fun AnimatedOrStaticImage(file: File, modifier: Modifier, maxPx: Int = 720, crop: Boolean = true) {
    // WebM — это видео (VP8/VP9), а не изображение: ImageDecoder его не декодирует, нужен
    // настоящий видеоплеер. Переиспользуем тот же безопасный проигрыватель, что и для видео-
    // сообщений, но закольцованным и без звука — так WebM-"стикер" ведёт себя как GIF/WebP.
    if (file.extension.lowercase() == "webm" && file.exists()) {
        SafeVideoSurface(file, modifier, looping = true, muted = true)
        return
    }
    val anim = remember(file.absolutePath) {
        if (Build.VERSION.SDK_INT >= 28 && file.extension.lowercase() in setOf("gif", "webp") && file.exists()) {
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) }.getOrNull() as? AnimatedImageDrawable
        } else null
    }
    if (anim != null && Build.VERSION.SDK_INT >= 28) {
        DisposableEffect(anim) { onDispose { anim.stop() } }
        AndroidView(
            modifier = modifier,
            factory = { ImageView(it).apply { scaleType = if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER } },
            update = { v -> v.setImageDrawable(anim); anim.start() }
        )
    } else {
        val img = remember(file.absolutePath) { Images.load(file, maxPx) }
        if (img != null) Image(img, null, modifier, contentScale = if (crop) ContentScale.Crop else ContentScale.Fit)
    }
}

/** Стикер: статичный (PNG/WebP) или анимированный (GIF / animated WebP, Android 9+ / WebM-видео). */
@Composable
fun StickerImage(file: File, modifier: Modifier, maxPx: Int = 512) {
    AnimatedOrStaticImage(file, modifier, maxPx, crop = false)
}

/** Обрезка видео "по центру" (как CENTER_CROP), чтобы заполнить всю область миниатюры. */
/** Обрезка видео «по заполнению», как ContentScale.Crop. ax/ay (-1..1) — какая часть кадра
 *  остаётся видна: -1 — левый/верхний край, 0 — центр, 1 — правый/нижний (как BiasAlignment). */
private fun centerCropMedia(v: TextureView, vw: Int, vh: Int, ax: Float = 0f, ay: Float = 0f) {
    if (vw <= 0 || vh <= 0 || v.width == 0 || v.height == 0) return
    val viewW = v.width.toFloat(); val viewH = v.height.toFloat()
    val scale = maxOf(viewW / vw, viewH / vh)
    val px = viewW * (ax.coerceIn(-1f, 1f) + 1f) / 2f
    val py = viewH * (ay.coerceIn(-1f, 1f) + 1f) / 2f
    v.setTransform(Matrix().apply { setScale(vw * scale / viewW, vh * scale / viewH, px, py) })
}

class VideoPlaybackController {
    internal var seekFn: ((Int) -> Unit)? = null
    fun seekTo(ms: Int) { seekFn?.invoke(ms) }
}

private class SafeVideoHolder {
    val player = MediaPlayer()
    var prepared = false
    var released = false
    var surface: Surface? = null
    var videoW = 0
    var videoH = 0
    var view: TextureView? = null
    var ax = 0f
    var ay = 0f
}

/**
 * Единая жизненно-безопасная обёртка над TextureView + MediaPlayer:
 * корректно освобождает Surface, не вызывает start/pause/playbackParams в состоянии Idle/Released
 * и использует async prepareAsync(), чтобы не блокировать UI-поток.
 */
@Composable
fun SafeVideoSurface(
    file: File,
    modifier: Modifier = Modifier,
    looping: Boolean = false,
    muted: Boolean = false,
    playing: Boolean = true,
    speed: Float = 1f,
    controller: VideoPlaybackController? = null,
    onPrepared: (durationMs: Long) -> Unit = {},
    onProgress: (posMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onCompletion: () -> Unit = {},
    onError: () -> Unit = {},
    alignX: Float = 0f,
    alignY: Float = 0f
) {
    val holder = remember(file.absolutePath) { SafeVideoHolder() }
    holder.ax = alignX; holder.ay = alignY
    // Смена видимой части кадра (перетаскивание фона) — сразу пересчитываем обрезку.
    LaunchedEffect(holder, alignX, alignY) {
        val v = holder.view
        if (v != null && holder.videoW > 0 && holder.videoH > 0) centerCropMedia(v, holder.videoW, holder.videoH, alignX, alignY)
    }
    DisposableEffect(holder, controller) {
        if (controller != null) {
            controller.seekFn = { ms ->
                if (!holder.released && holder.prepared) {
                    runCatching { holder.player.seekTo(ms.coerceAtLeast(0)) }
                }
            }
        }
        onDispose {
            if (controller != null) controller.seekFn = null
            holder.released = true
            holder.prepared = false
            runCatching { holder.player.setSurface(null) }
            runCatching { holder.player.release() }
            runCatching { holder.surface?.release() }
            holder.surface = null
        }
    }
    LaunchedEffect(holder, speed) {
        if (!holder.released && holder.prepared) {
            runCatching { holder.player.playbackParams = holder.player.playbackParams.setSpeed(speed) }
        }
    }
    LaunchedEffect(holder, playing) {
        if (!holder.released && holder.prepared) {
            runCatching {
                if (playing && !holder.player.isPlaying) holder.player.start()
                else if (!playing && holder.player.isPlaying) holder.player.pause()
            }
        }
    }
    LaunchedEffect(holder) {
        while (true) {
            if (!holder.released && holder.prepared) {
                val pos = runCatching { holder.player.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { holder.player.duration.toLong() }.getOrDefault(0L)
                if (dur > 0L) onProgress(pos, dur)
            }
            delay(200)
        }
    }
    androidx.compose.runtime.key(file.absolutePath) {
    AndroidView(modifier = modifier, factory = { c ->
        TextureView(c).apply {
            val view = this
            holder.view = view
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    if (holder.released || !file.exists()) { onError(); return }
                    try {
                        holder.prepared = false
                        runCatching { holder.player.reset() }
                        val surf = Surface(st)
                        holder.surface?.let { old -> runCatching { old.release() } }
                        holder.surface = surf
                        holder.player.setDataSource(file.absolutePath)
                        holder.player.setSurface(surf)
                        holder.player.isLooping = looping
                        if (muted) holder.player.setVolume(0f, 0f)
                        holder.player.setOnVideoSizeChangedListener { _, vw, vh ->
                            holder.videoW = vw
                            holder.videoH = vh
                            centerCropMedia(view, vw, vh, holder.ax, holder.ay)
                        }
                        holder.player.setOnPreparedListener { mp ->
                            if (holder.released) return@setOnPreparedListener
                            holder.prepared = true
                            val dur = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                            if (speed != 1f) runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
                            if (playing) runCatching { mp.start() }
                            onPrepared(dur)
                        }
                        holder.player.setOnCompletionListener { if (!holder.released) onCompletion() }
                        holder.player.setOnErrorListener { _, _, _ -> holder.prepared = false; onError(); true }
                        holder.player.prepareAsync()
                    } catch (_: Throwable) {
                        holder.prepared = false
                        onError()
                    }
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                    if (holder.videoW > 0 && holder.videoH > 0) centerCropMedia(view, holder.videoW, holder.videoH, holder.ax, holder.ay)
                }
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    holder.prepared = false
                    runCatching { holder.player.setSurface(null) }
                    runCatching { holder.surface?.release() }
                    holder.surface = null
                    return true
                }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
    })
    }
}

/** Тихий зацикленный автопроигрыватель видео для миниатюр-предпросмотров (в чате, в «Хламе»,
 *  в диалоге отправки файла) — видео «двигается» уже в самом предпросмотре, без отдельного
 *  открытия на весь экран. Если проигрывание не удалось — показывается статичный кадр. */
@Composable
fun InlineVideoPreview(file: File, modifier: Modifier = Modifier, alignX: Float = 0f, alignY: Float = 0f) {
    var failed by remember(file.absolutePath) { mutableStateOf(false) }
    if (failed) {
        val thumb = remember(file.absolutePath) { Images.videoThumb(file) }
        Box(modifier) { thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = BiasAlignment(alignX, alignY)) } }
        return
    }
    SafeVideoSurface(
        file = file,
        modifier = modifier,
        looping = true,
        muted = true,
        playing = true,
        onError = { failed = true },
        alignX = alignX,
        alignY = alignY
    )
}

/** Полноэкранный просмотр фото. Если secure = true (например, исчезающее фото),
 *  на время показа включается FLAG_SECURE — запрет скриншотов и записи экрана. */
@Composable
fun PhotoViewer(file: File, secure: Boolean = false, onDismiss: () -> Unit) {
    if (secure) {
        val lock = com.illusion.messenger.IllusionApp.instance.lock
        DisposableEffect(Unit) {
            lock.pushSecureView()
            onDispose { lock.popSecureView() }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
            val img = remember(file.absolutePath) { Images.load(file, 2560) }
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

/** Полноэкранный просмотр нескольких фото (например, фото-альбома) с листанием свайпом.
 *  Фото загружаются лениво — только видимая и соседние страницы. Тап — закрыть. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PhotoGalleryViewer(files: List<File>, start: Int, secure: Boolean = false, onDismiss: () -> Unit) {
    if (files.size <= 1) { files.firstOrNull()?.let { PhotoViewer(it, secure, onDismiss) }; return }
    if (secure) {
        val lock = com.illusion.messenger.IllusionApp.instance.lock
        DisposableEffect(Unit) {
            lock.pushSecureView()
            onDispose { lock.popSecureView() }
        }
    }
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = start.coerceIn(0, files.lastIndex)) { files.size }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            androidx.compose.foundation.pager.HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(),
                pageSpacing = 12.dp, beyondViewportPageCount = 1, key = { files[it].absolutePath }) { page ->
                val f = files[page]
                val img by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, f.absolutePath) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Images.load(f, 2560) }
                }
                Box(Modifier.fillMaxSize().clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    val loaded = img
                    if (loaded != null) Image(loaded, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
            Text("${pager.currentPage + 1} / ${files.size}", color = Color.White, fontSize = 15.sp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 28.dp)
                    .background(Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 4.dp))
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)) {
                files.indices.forEach { i ->
                    Box(Modifier.padding(horizontal = 3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp)
                        .background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.4f), androidx.compose.foundation.shape.CircleShape))
                }
            }
        }
    }
}

/** Открыть файл во внешнем приложении или поделиться им. */
fun openMedia(ctx: Context, file: File, name: String?, share: Boolean) {
    val uri = runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file) }.getOrNull()
    if (uri == null) { toast(ctx, "No app"); return }
    val ext = (name ?: file.name).substringAfterLast('.', "").lowercase()
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    val intent = if (share) Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("", uri)
    } else Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        clipData = ClipData.newRawUri("", uri)
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { ctx.startActivity(Intent.createChooser(intent, name ?: file.name)) }
    catch (_: ActivityNotFoundException) { toast(ctx, "No app") }
    catch (_: Exception) { toast(ctx, "No app") }
}

@Composable
fun SwitchItem(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val t = LocalAppTheme.current
    Row(
        Modifier.roundedRow().clickable { onChange(!checked) }.padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(t.text), fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = Color(t.secondary), fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun FileIconBox(tint: Color, content: @Composable () -> Unit) {
    Box(Modifier.size(44.dp).background(tint, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) { content() }
}
