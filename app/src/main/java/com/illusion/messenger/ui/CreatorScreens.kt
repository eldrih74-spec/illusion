package com.illusion.messenger.ui

import com.illusion.messenger.ui.icons.Ic
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.Images
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Canvas as ACanvas
import android.graphics.Paint as APaint
import android.graphics.Path as APath

data class PaintStroke(val points: List<Offset>, val color: Color, val width: Float)

private val PALETTE = listOf(
    Color.Black, Color.White, Color(0xFFE53935), Color(0xFFFF9800), Color(0xFFFFEB3B), Color(0xFF4CAF50),
    Color(0xFF00BCD4), Color(0xFF2196F3), Color(0xFF9C27B0), Color(0xFFE91E63), Color(0xFF795548)
)

private fun DrawScope.drawPaintStroke(st: PaintStroke) {
    if (st.points.isEmpty()) return
    if (st.points.size == 1) { drawCircle(st.color, st.width / 2, st.points[0]); return }
    val p = Path().apply {
        moveTo(st.points[0].x, st.points[0].y)
        for (i in 1 until st.points.size) lineTo(st.points[i].x, st.points[i].y)
    }
    drawPath(p, st.color, style = Stroke(width = st.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

fun drawCaption(canvas: ACanvas, text: String, size: Float) {
    if (text.isBlank()) return
    val ts = size * 0.12f
    val outline = APaint(APaint.ANTI_ALIAS_FLAG).apply {
        textSize = ts; textAlign = APaint.Align.CENTER; style = APaint.Style.STROKE
        strokeWidth = ts * 0.18f; strokeJoin = APaint.Join.ROUND
        color = android.graphics.Color.BLACK; typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val fill = APaint(outline).apply { style = APaint.Style.FILL; color = android.graphics.Color.WHITE }
    val y = size * 0.93f
    canvas.drawText(text, size / 2, y, outline)
    canvas.drawText(text, size / 2, y, fill)
}

/** Склеиваем картинку + рисунок + подпись в итоговый PNG/WebP нужного размера. */
fun renderBitmap(out: Int, base: Bitmap?, strokes: List<PaintStroke>, canvasPx: Float, caption: String): Bitmap {
    val bmp = Bitmap.createBitmap(out, out, Bitmap.Config.ARGB_8888)
    val c = ACanvas(bmp)
    val k = out / canvasPx
    base?.let { c.drawBitmap(it, null, android.graphics.Rect(0, 0, out, out), APaint(APaint.FILTER_BITMAP_FLAG)) }
    val p = APaint(APaint.ANTI_ALIAS_FLAG).apply {
        style = APaint.Style.STROKE; strokeCap = APaint.Cap.ROUND; strokeJoin = APaint.Join.ROUND
    }
    strokes.forEach { st ->
        p.color = st.color.toArgb()
        p.strokeWidth = st.width * k
        if (st.points.size == 1) {
            p.style = APaint.Style.FILL
            c.drawCircle(st.points[0].x * k, st.points[0].y * k, st.width * k / 2, p)
            p.style = APaint.Style.STROKE
        } else {
            val path = APath()
            st.points.forEachIndexed { i, o -> if (i == 0) path.moveTo(o.x * k, o.y * k) else path.lineTo(o.x * k, o.y * k) }
            c.drawPath(path, p)
        }
    }
    drawCaption(c, caption, out.toFloat())
    return bmp
}

// ============================== Редактор смайликов / стикеров ==============================
@Composable
fun CreatorScreen(nav: Nav, sticker: Boolean, packId: String?) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val outSize = if (sticker) 512 else 128

    var base by remember { mutableStateOf<Bitmap?>(null) }
    val baseImage = remember(base) { base?.asImageBitmap() }
    val strokes = remember { mutableStateListOf<PaintStroke>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var color by remember { mutableStateOf(Color.Black) }
    var width by remember { mutableFloatStateOf(14f) }
    var caption by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var canvasPx by remember { mutableFloatStateOf(1f) }
    var targetPack by remember { mutableStateOf(packId ?: store.packs.firstOrNull()?.id) }
    var customColor by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val loaded = withContext(Dispatchers.IO) { Images.loadSquare(ctx, uri, 512) }
            if (loaded != null) base = loaded else toast(ctx, s["photo_failed"])
        }
    }

    fun save() {
        if (base == null && strokes.isEmpty()) { toast(ctx, s["empty_canvas"]); return }
        val bmp = renderBitmap(outSize, base, strokes.toList(), canvasPx, if (sticker) caption else "")
        if (sticker) {
            val pid = targetPack ?: store.createPack(s["my_stickers"])
            store.addSticker(pid, store.saveMedia(Images.toWebp(bmp), "webp"))
        } else {
            val c = code.trim().lowercase()
            if (!Regex("[a-z0-9_]{2,32}").matches(c)) { toast(ctx, s["emoji_code_invalid"]); return }
            store.addEmoji(c, store.saveMedia(Images.toPng(bmp), "png"))
        }
        nav.back()
    }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(if (sticker) s["new_sticker"] else s["new_emoji"], onBack = { nav.back() }, actions = {
            IconButton(onClick = { save() }) { Icon(Ic.Check, null, tint = Color.White) }
        })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFE0E0E0)).border(1.dp, Color(t.secondary).copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                    .onSizeChanged { sz: IntSize -> canvasPx = sz.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(color, width) {
                        detectTapGestures { o -> strokes.add(PaintStroke(listOf(o), color, width)) }
                    }
                    .pointerInput(color, width) {
                        detectDragGestures(
                            onDragStart = { o -> current = listOf(o) },
                            onDrag = { change, _ -> change.consume(); current = current + change.position },
                            onDragEnd = { if (current.isNotEmpty()) strokes.add(PaintStroke(current, color, width)); current = emptyList() },
                            onDragCancel = { current = emptyList() }
                        )
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    baseImage?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
                    strokes.forEach { drawPaintStroke(it) }
                    if (current.isNotEmpty()) drawPaintStroke(PaintStroke(current, color, width))
                    if (sticker && caption.isNotBlank()) drawIntoCanvas { drawCaption(it.nativeCanvas, caption, size.width) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { picker.launch("image/*") }) {
                    Icon(Ic.Image, null); Spacer(Modifier.width(4.dp)); Text(s["from_gallery"])
                }
                IconButton(onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }) {
                    Icon(Ic.Undo, s["undo"], tint = Color(t.text))
                }
                IconButton(onClick = { strokes.clear(); base = null }) { Icon(Ic.Delete, s["clear"], tint = Color(t.text)) }
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PALETTE) { c ->
                    Box(
                        Modifier.size(34.dp).clip(CircleShape)
                            .background(if (c == color) Color(t.accent) else Color.Gray.copy(alpha = 0.4f)).padding(3.dp)
                            .clip(CircleShape).background(c).clickable { color = c }
                    )
                }
                item {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(t.bubbleIn)).clickable { customColor = true },
                        contentAlignment = Alignment.Center) { Icon(Ic.Palette, null, tint = Color(t.accent)) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(s["brush"] + ": " + width.toInt(), color = Color(t.text))
            Slider(value = width, onValueChange = { width = it }, valueRange = 2f..60f)

            if (sticker) {
                OutlinedTextField(caption, { caption = it.take(24) }, label = { Text(s["caption"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text(s["pack"], fontWeight = FontWeight.SemiBold, color = Color(t.text))
                store.packs.forEach { p ->
                    Row(Modifier.fillMaxWidth().clickable { targetPack = p.id }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = targetPack == p.id, onClick = { targetPack = p.id })
                        Text(p.name + " (" + p.stickers.size + ")", color = Color(t.text))
                    }
                }
                if (store.packs.isEmpty()) Text("→ " + s["my_stickers"], color = Color(t.secondary))
            } else {
                OutlinedTextField(code, { v -> code = v.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(32) },
                    label = { Text(s["emoji_code"]) }, prefix = { Text(":") }, suffix = { Text(":") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (customColor) ColorPickerDialog(color.toArgb(), onDismiss = { customColor = false }) { v -> color = Color(v); customColor = false }
}

// ============================== Мои смайлики ==============================
@Composable
fun EmojiManagerScreen(nav: Nav) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["my_emoji"], onBack = { nav.back() }, actions = {
            IconButton(onClick = { nav.go(Screen.Creator(sticker = false, packId = null)) }) { Icon(Ic.Add, null, tint = Color.White) }
        })
        if (store.emojis.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(s["no_emoji"], color = Color(t.secondary))
        } else LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxSize().padding(8.dp)) {
            gridItems(store.emojis.distinctBy { it.code }, key = { it.code }) { e ->
                val mediaFile = remember(e.file) { store.media(e.file) }
                Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (mediaFile.exists()) StickerImage(mediaFile, Modifier.size(56.dp), 128)
                    Text(":${e.code}:", fontSize = 11.sp, color = Color(t.text), maxLines = 1)
                    IconButton(onClick = { store.removeEmoji(e.code) }) { Icon(Ic.Delete, null, tint = Color(t.secondary)) }
                }
            }
        }
    }
}

// ============================== Наборы стикеров ==============================
// Долгое нажатие на стикер — удалить его из набора
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerManagerScreen(nav: Nav) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var newPack by remember { mutableStateOf(false) }
    var packToDelete by remember { mutableStateOf<String?>(null) }
    var gifTarget by rememberSaveable { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Готовые анимации (GIF / animated WebP / WebM-видео) добавляются в набор как есть
    val gifPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val pid = gifTarget
        gifTarget = null
        if (uri != null && pid != null) scope.launch {
            val mime = ctx.contentResolver.getType(uri)
            val ext = when (mime) {
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "video/webm" -> "webm"
                else -> withContext(Dispatchers.IO) { Images.displayName(ctx, uri) }
                    ?.substringAfterLast('.', "")?.lowercase()?.takeIf { it in setOf("gif", "webp", "webm") }
            }
            if (ext == null) { toast(ctx, s["animated_only"]); return@launch }
            val saved = withContext(Dispatchers.IO) {
                // WebM-видео обычно весит больше, чем GIF/WebP того же содержания — даём ему более щедрый лимит.
                val limit = if (ext == "webm") 8L * 1024 * 1024 else 3L * 1024 * 1024
                val bytes = Images.readLimited(ctx, uri, limit) ?: return@withContext null
                store.saveMedia(bytes, ext)
            }
            if (saved == null) toast(ctx, s["animated_too_big"]) else store.addSticker(pid, saved)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["stickers"], onBack = { nav.back() }, actions = {
            IconButton(onClick = { newPack = true }) { Icon(Ic.Add, null, tint = Color.White) }
        })
        if (store.packs.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            TextButton(onClick = { newPack = true }) { Text("+ " + s["new_pack"]) }
        } else LazyColumn(Modifier.fillMaxSize()) {
            items(store.packs.distinctBy { it.id }, key = { it.id }) { p ->
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color(t.text), modifier = Modifier.weight(1f))
                        // "image/*" заставляет систему открыть урезанный альбомный пикер (Google Photos
                        // и похожие), который часто вообще не показывает GIF/animated WebP файлы.
                        // "*/*" открывает обычный проводник (Файлы/Загрузки и т.д.), где эти файлы видны.
                        IconButton(onClick = { gifTarget = p.id; gifPicker.launch("*/*") }) { Icon(Ic.Gif, s["import_animated"], tint = Color(t.accent)) }
                        IconButton(onClick = { packToDelete = p.id }) { Icon(Ic.Delete, null, tint = Color(t.secondary)) }
                    }
                    p.stickers.distinctBy { it.id }.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { st ->
                                Box(Modifier.weight(1f).aspectRatio(1f).padding(4.dp).combinedClickable(onClick = {}, onLongClick = { store.removeSticker(p.id, st.id) })) {
                                    StickerImage(store.media(st.file), Modifier.fillMaxSize(), 256)
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    // Обычный (нарисованный) стикер теперь можно добавить в ЛЮБОЙ набор, а не только
                    // в пустой — раньше кнопка пропадала после первого добавленного стикера.
                    TextButton(onClick = { nav.go(Screen.Creator(sticker = true, packId = p.id)) }) { Text("+ " + s["add_sticker"]) }
                }
            }
        }
    }

    if (newPack) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newPack = false },
            title = { Text(s["new_pack"]) },
            text = { OutlinedTextField(name, { name = it.take(30) }, label = { Text(s["pack_name"]) }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                val id = store.createPack(name.ifBlank { s["my_stickers"] })
                newPack = false
                nav.go(Screen.Creator(sticker = true, packId = id))
            }) { Text(s["create"]) } },
            dismissButton = { TextButton(onClick = { newPack = false }) { Text(s["cancel"]) } }
        )
    }
    packToDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { packToDelete = null },
            title = { Text(s["delete"] + "?") },
            text = { Text(store.packs.firstOrNull { it.id == id }?.name ?: "") },
            confirmButton = { TextButton(onClick = { store.deletePack(id); packToDelete = null }) { Text(s["delete"], color = Color(0xFFE53935)) } },
            dismissButton = { TextButton(onClick = { packToDelete = null }) { Text(s["cancel"]) } }
        )
    }
}
