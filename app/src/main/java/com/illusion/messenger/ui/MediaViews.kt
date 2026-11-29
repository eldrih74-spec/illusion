package com.illusion.messenger.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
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

/** Стикер: статичный (PNG/WebP) или анимированный (GIF / animated WebP, Android 9+). */
@Composable
fun StickerImage(file: File, modifier: Modifier, maxPx: Int = 512) {
    val anim = remember(file.absolutePath) {
        if (Build.VERSION.SDK_INT >= 28 && file.extension.lowercase() in setOf("gif", "webp") && file.exists()) {
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) }.getOrNull() as? AnimatedImageDrawable
        } else null
    }
    if (anim != null && Build.VERSION.SDK_INT >= 28) {
        DisposableEffect(anim) { onDispose { anim.stop() } }
        AndroidView(
            modifier = modifier,
            factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
            update = { v -> v.setImageDrawable(anim); anim.start() }
        )
    } else {
        val img = remember(file.absolutePath) { Images.load(file, maxPx) }
        if (img != null) Image(img, null, modifier)
    }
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
