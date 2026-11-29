package com.illusion.messenger.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.media.MediaPlayer
import android.os.Build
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
import java.io.File

/** Статичное (JPEG/PNG) или анимированное (GIF / animated WebP, Android 9+) изображение —
 *  используется и для стикеров, и для обычных фото/файлов с анимацией (например, GIF-файл),
 *  чтобы такие файлы по-настоящему «двигались» уже в самом предпросмотре, а не только при
 *  открытии на весь экран. */
@Composable
fun AnimatedOrStaticImage(file: File, modifier: Modifier, maxPx: Int = 720, crop: Boolean = true) {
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

/** Стикер: статичный (PNG/WebP) или анимированный (GIF / animated WebP, Android 9+). */
@Composable
fun StickerImage(file: File, modifier: Modifier, maxPx: Int = 512) {
    AnimatedOrStaticImage(file, modifier, maxPx, crop = false)
}

/** Обрезка видео "по центру" (как CENTER_CROP), чтобы заполнить всю область миниатюры. */
private fun centerCropMedia(v: TextureView, vw: Int, vh: Int) {
    if (vw <= 0 || vh <= 0 || v.width == 0 || v.height == 0) return
    val viewW = v.width.toFloat(); val viewH = v.height.toFloat()
    val scale = maxOf(viewW / vw, viewH / vh)
    v.setTransform(Matrix().apply { setScale(vw * scale / viewW, vh * scale / viewH, viewW / 2f, viewH / 2f) })
}

/** Тихий зацикленный автопроигрыватель видео для миниатюр-предпросмотров (в чате, в «Хламе»,
 *  в диалоге отправки файла) — видео «двигается» уже в самом предпросмотре, без отдельного
 *  открытия на весь экран. Если проигрывание не удалось — показывается статичный кадр. */
@Composable
fun InlineVideoPreview(file: File, modifier: Modifier = Modifier) {
    var failed by remember(file.absolutePath) { mutableStateOf(false) }
    if (failed) {
        val thumb = remember(file.absolutePath) { Images.videoThumb(file) }
        Box(modifier) { thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        return
    }
    val player = remember(file.absolutePath) { MediaPlayer() }
    DisposableEffect(player) { onDispose { runCatching { player.release() } } }
    AndroidView(modifier = modifier, factory = { c ->
        TextureView(c).apply {
            val view = this
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    try {
                        player.setDataSource(file.absolutePath)
                        player.setSurface(android.view.Surface(st))
                        player.isLooping = true
                        player.setVolume(0f, 0f)
                        player.setOnVideoSizeChangedListener { _, vw, vh -> centerCropMedia(view, vw, vh) }
                        player.setOnPreparedListener { runCatching { it.start() } }
                        player.setOnErrorListener { _, _, _ -> failed = true; true }
                        player.prepareAsync()
                    } catch (e: Exception) { failed = true }
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean = true
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
    })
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

/** Открыть файл во внешнем приложении или поделиться им. */
fun openMedia(ctx: Context, file: File, name: String?, share: Boolean) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    val ext = (name ?: file.name).substringAfterLast('.', "").lowercase()
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    val intent = if (share) Intent(Intent.ACTION_SEND).apply { type = mime; putExtra(Intent.EXTRA_STREAM, uri) }
                 else Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, mime) }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { ctx.startActivity(Intent.createChooser(intent, name ?: file.name)) }
    catch (e: ActivityNotFoundException) { toast(ctx, "No app") }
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
