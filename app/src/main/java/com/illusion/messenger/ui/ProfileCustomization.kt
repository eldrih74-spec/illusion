package com.illusion.messenger.ui

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.BiasAlignment
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.Images
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.theme.PROFILE_BG_ICONS
import com.illusion.messenger.theme.ThemeManager
import com.illusion.messenger.ui.icons.Ic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Значок рядом с именем (эмодзи или своя маленькая картинка). Видно только у вас в приложении. */
@Composable
fun NameBadge(id: String, size: Dp = 24.dp) {
    val themes = IllusionApp.instance.themes
    val badge = themes.badgeFor(id)
    if (badge.isEmpty) return
    Spacer(Modifier.width(5.dp))
    Box(
        Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (badge.image != null) {
            // Без remember(): так же, как Avatars.image() — themes.badgeImage() сам читает badgeVersion[id]
            // и подписывает эту композицию на изменения, поэтому картинка обновляется сразу после выбора новой.
            val img = themes.badgeImage(id)
            if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
        } else if (badge.emoji != null) {
            Text(badge.emoji, fontSize = (size.value * 0.85f).sp)
        }
    }
}

/** Диалог выбора значка: эмодзи из стандартного набора, своя картинка или «без значка». */
@Composable
fun BadgePickerDialog(id: String, onDismiss: () -> Unit) {
    val themes = IllusionApp.instance.themes
    val ctx = LocalContext.current
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    var pickingEmoji by remember { mutableStateOf(false) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { Images.compressPhoto(ctx, uri, 256) }
            if (b != null) { themes.setBadgeImage(id, b); onDismiss() } else toast(ctx, s["photo_failed"])
        }
    }

    if (pickingEmoji) {
        EmojiGridDialog(onDismiss = { pickingEmoji = false }) { emoji ->
            themes.setBadgeEmoji(id, emoji); pickingEmoji = false; onDismiss()
        }
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["name_badge"]) },
        text = {
            Column {
                val isSelf = id == IllusionApp.instance.store.myId
                Text(s[if (isSelf) "badge_hint_self" else "badge_hint"], color = Color(t.secondary), fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
                PickerRow(Ic.EmojiEmotions, s["badge_emoji"]) { pickingEmoji = true }
                PickerRow(Ic.Photo, s["badge_own_image"]) { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                if (!themes.badgeFor(id).isEmpty) PickerRow(Ic.Close, s["badge_none"]) { themes.clearBadge(id); onDismiss() }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["close"]) } }
    )
}

@Composable
private fun PickerRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color(t.accent))
        Spacer(Modifier.width(14.dp))
        Text(label, color = Color(t.text))
    }
}

/** Простая сетка стандартных эмодзи для выбора значка. Используется и для значка у имени, и для значка темы. */
@Composable
fun EmojiGridDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val s = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["badge_pick_emoji"]) },
        text = {
            LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.height(320.dp)) {
                gridItems(STANDARD_EMOJI) { e ->
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onPick(e) },
                        contentAlignment = Alignment.Center
                    ) { Text(e, fontSize = 24.sp) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["close"]) } }
    )
}

/** Фон шапки профиля: сплошной цвет темы, узор из значка, своя картинка или своё зацикленное видео (без звука). */
@Composable
fun ProfileBackdrop(id: String, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val themes = IllusionApp.instance.themes
    val t = LocalAppTheme.current
    val bg = themes.profileBgFor(id)
    Box(modifier.background(Color(t.primary))) {
        // matchParentSize(), а не fillMaxSize(): высота этой шапки определяется её содержимым (аватар, имя, кнопки),
        // а не задана заранее. При fillMaxSize() в таком случае слой фона мерился бы с неограниченной высотой
        // и схлопывался в нулевой размер — поэтому значки/видео не были видны. matchParentSize() ждёт,
        // когда Box посчитает размер по остальным детям (ниже, content()), и только потом подстраивается под него.
        when (bg.mode) {
            "icons" -> if (bg.icon != null) IconPatternBg(bg.icon, Modifier.matchParentSize())
            "image" -> {
                // Без remember(): как Avatars.image() — themes.profileBgImage() сам читает profileBgVersion[id]
                // и подписывает эту композицию, поэтому картинка обновляется сразу после выбора новой.
                val img = themes.profileBgImage(id)
                if (img != null) Image(img, null, contentScale = ContentScale.Crop, alignment = BiasAlignment(bg.fx, bg.fy), modifier = Modifier.matchParentSize())
            }
            "video" -> {
                val file = themes.profileBgVideoFile(id)
                if (file != null) key(file.absolutePath) { InlineVideoPreview(file, Modifier.matchParentSize(), bg.fx, bg.fy) }
            }
        }
        content()
    }
}

/** Узор: выбранный значок повторяется по шапке сеткой. Тёмный полупрозрачный слой-скрим гарантирует контраст
 *  независимо от цвета шапки (primary может быть почти любым, в т.ч. очень светлым), сам значок рисуется
 *  поверх него белым с высокой альфой — видно всегда, а не только на удачно подобранных темах. */
@Composable
private fun IconPatternBg(icon: String, modifier: Modifier = Modifier) {
    Box(modifier) {
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.10f)))
        Column(Modifier.fillMaxSize()) {
            repeat(4) { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                    repeat(6) { col ->
                        Text(icon, fontSize = 24.sp, color = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.padding(top = if ((row + col) % 2 == 0) 0.dp else 10.dp))
                    }
                }
            }
        }
    }
}

/** Зацикленное фоновое видео без звука делегируется общему безопасному плееру InlineVideoPreview. */

/**
 * Оформление профиля собеседника «как в Telegram»: показывает значок у имени и фон профиля
 * ровно так, как их выбрал сам собеседник — независимо от того, что вы могли настроить лично
 * для себя в этом чате (личная настройка всё равно остаётся в приоритете в самом профиле,
 * а в этом окне всегда видно оригинал, который транслирует собеседник).
 */
@Composable
fun PeerDecorationDialog(id: String, onDismiss: () -> Unit) {
    val themes = IllusionApp.instance.themes
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val badge = themes.peerBadgeOnly(id)
    val bg = themes.peerProfileBgOnly(id)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["peer_decoration"]) },
        text = {
            Column {
                Text(s["peer_decoration_hint"], color = Color(t.secondary), fontSize = 12.sp, modifier = Modifier.padding(bottom = 14.dp))

                Text(s["peer_badge_label"], color = Color(t.text), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                if (badge == null) {
                    Text(s["peer_badge_none"], color = Color(t.secondary), fontSize = 13.sp)
                } else {
                    Box(
                        Modifier.size(56.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (badge.image != null) {
                            val img = themes.peerBadgeImageOnly(id)
                            if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                        } else if (badge.emoji != null) {
                            Text(badge.emoji, fontSize = 40.sp)
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text(s["peer_bg_label"], color = Color(t.text), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                if (bg == null) {
                    Text(s["peer_bg_none"], color = Color(t.secondary), fontSize = 13.sp)
                } else {
                    Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(16.dp)).background(Color(t.primary))) {
                        when (bg.mode) {
                            "icons" -> if (bg.icon != null) IconPatternBg(bg.icon, Modifier.matchParentSize())
                            "image" -> {
                                val img = themes.peerProfileBgImageOnly(id)
                                if (img != null) Image(img, null, contentScale = ContentScale.Crop, alignment = BiasAlignment(bg.fx, bg.fy), modifier = Modifier.matchParentSize())
                            }
                            "video" -> {
                                val file = themes.peerProfileBgVideoFileOnly(id)
                                if (file != null) key(file.absolutePath) { InlineVideoPreview(file, Modifier.matchParentSize(), bg.fx, bg.fy) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["close"]) } }
    )
}

/** Готовые значки «отправлено/прочитано» на выбор, плюс можно поставить свой через стандартную сетку эмодзи. */
val CHECK_ICON_PRESETS = listOf("✓", "✔", "☑", "●", "★", "♥")
val PENDING_ICON_PRESETS = listOf("🕓", "⏳", "⌛", "…")

/** Диалог выбора значков галочек: отдельно «отправлено», отдельно «ждёт отправки». «Доставлено/прочитано» — тот же значок дважды. */
@Composable
fun CheckIconsPickerDialog(onDismiss: () -> Unit) {
    val themes = IllusionApp.instance.themes
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var pickingCustomFor by remember { mutableStateOf<String?>(null) }   // "check" | "pending"

    if (pickingCustomFor != null) {
        EmojiGridDialog(onDismiss = { pickingCustomFor = null }) { emoji ->
            if (pickingCustomFor == "check") themes.updateCheckIcon(emoji) else themes.updatePendingIcon(emoji)
            pickingCustomFor = null
        }
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["check_icons"]) },
        text = {
            Column {
                Text(s["check_icons_hint"], color = Color(t.secondary), fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))

                Text(s["check_icon_sent"] + " / " + s["check_icon_read"], color = Color(t.text), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CHECK_ICON_PRESETS.forEach { icon ->
                        IconChoiceChip(icon, selected = themes.checkIcon == icon) { themes.updateCheckIcon(icon) }
                    }
                    IconChoiceChip("+", selected = themes.checkIcon !in CHECK_ICON_PRESETS) { pickingCustomFor = "check" }
                }

                Spacer(Modifier.height(16.dp))
                Text(s["check_icon_pending"], color = Color(t.text), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PENDING_ICON_PRESETS.forEach { icon ->
                        IconChoiceChip(icon, selected = themes.pendingIcon == icon) { themes.updatePendingIcon(icon) }
                    }
                    IconChoiceChip("+", selected = themes.pendingIcon !in PENDING_ICON_PRESETS) { pickingCustomFor = "pending" }
                }

                Spacer(Modifier.height(14.dp))
                PickerRow(Ic.Restore, s["check_icons_reset"]) { themes.resetCheckIcons() }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["close"]) } }
    )
}

@Composable
private fun IconChoiceChip(icon: String, selected: Boolean, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Box(
        Modifier.size(40.dp).clip(CircleShape)
            .background(if (selected) Color(t.accent) else Color(t.secondary).copy(alpha = 0.15f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(icon, fontSize = 18.sp, color = if (selected) Color.White else Color(t.text)) }
}

/** Диалог выбора фона профиля: как в теме, значками, своей картинкой или своим видео. */
@Composable
fun ProfileBgPickerDialog(id: String, onDismiss: () -> Unit) {
    val themes = IllusionApp.instance.themes
    val ctx = LocalContext.current
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    var pickingIcon by remember { mutableStateOf(false) }
    // После выбора картинки/видео сразу предлагаем подвинуть видимую часть, чтобы нужное не обрезалось.
    var positioning by remember { mutableStateOf(false) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { Images.compressPhoto(ctx, uri, 1280) }
            if (b != null) { themes.setProfileBgImage(id, b); positioning = true } else toast(ctx, s["photo_failed"])
        }
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openInputStream(uri)?.use { inp ->
                        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16384); var total = 0L
                        while (true) {
                            val n = inp.read(buf); if (n < 0) break; total += n
                            if (total > 8 * 1024 * 1024) return@runCatching null
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                }.getOrNull()
            }
            if (bytes != null) { themes.setProfileBgVideo(id, bytes); positioning = true } else toast(ctx, s["pbg_video_too_big"])
        }
    }

    if (positioning) {
        ProfileBgPositionDialog(id) { positioning = false; onDismiss() }
        return
    }

    if (pickingIcon) {
        AlertDialog(
            onDismissRequest = { pickingIcon = false },
            title = { Text(s["pbg_pick_icon"]) },
            text = {
                LazyVerticalGrid(GridCells.Adaptive(48.dp), Modifier.height(220.dp)) {
                    gridItems(PROFILE_BG_ICONS) { icon ->
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(t.primary))
                                .clickable { themes.setProfileBgIcon(id, icon); pickingIcon = false; onDismiss() },
                            contentAlignment = Alignment.Center
                        ) { Text(icon, fontSize = 22.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingIcon = false }) { Text(s["close"]) } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["profile_bg"]) },
        text = {
            Column {
                val isSelf = id == IllusionApp.instance.store.myId
                Text(s[if (isSelf) "pbg_hint_self" else "pbg_hint"], color = Color(t.secondary), fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
                PickerRow(Ic.Wallpaper, s["pbg_default"]) { themes.clearProfileBg(id); onDismiss() }
                PickerRow(Ic.EmojiEmotions, s["pbg_icons"]) { pickingIcon = true }
                PickerRow(Ic.Photo, s["pbg_image"]) { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                PickerRow(Ic.Videocam, s["pbg_video"]) { pickVideo.launch(arrayOf("video/*")) }
                if (themes.profileBgs[id]?.mode.let { it == "image" || it == "video" })
                    PickerRow(Ic.Photo, s["pbg_position"]) { positioning = true }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["close"]) } }
    )
}

/** Перетаскивание видимой части картинки/видео фона профиля: пальцем двигаете кадр в рамке
 *  (вверх/вниз/влево/вправо), чтобы в шапку попала нужная часть, а не обрезанная середина. */
@Composable
fun ProfileBgPositionDialog(id: String, onDone: () -> Unit) {
    val themes = IllusionApp.instance.themes
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val bg = themes.profileBgFor(id)
    var fx by remember { mutableFloatStateOf(bg.fx) }
    var fy by remember { mutableFloatStateOf(bg.fy) }
    var boxW by remember { mutableFloatStateOf(1f) }
    var boxH by remember { mutableFloatStateOf(1f) }
    fun save() { themes.setProfileBgPosition(id, fx, fy); onDone() }
    AlertDialog(
        onDismissRequest = { save() },
        title = { Text(s["pbg_position"]) },
        text = {
            Column {
                Text(s["pbg_position_hint"], color = Color(t.secondary), fontSize = 12.sp, modifier = Modifier.padding(bottom = 10.dp))
                Box(
                    Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)).background(Color(t.primary))
                        .onSizeChanged { boxW = it.width.toFloat().coerceAtLeast(1f); boxH = it.height.toFloat().coerceAtLeast(1f) }
                        .pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                // Тянете кадр вправо — открывается его левая часть, и наоборот.
                                fx = (fx - drag.x * 2f / boxW).coerceIn(-1f, 1f)
                                fy = (fy - drag.y * 2f / boxH).coerceIn(-1f, 1f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    when (bg.mode) {
                        "image" -> {
                            val img = themes.profileBgImage(id)
                            if (img != null) Image(img, null, contentScale = ContentScale.Crop, alignment = BiasAlignment(fx, fy), modifier = Modifier.matchParentSize())
                        }
                        "video" -> {
                            val file = themes.profileBgVideoFile(id)
                            if (file != null) key(file.absolutePath) { InlineVideoPreview(file, Modifier.matchParentSize(), fx, fy) }
                        }
                    }
                    Text("\u2725", color = Color.White.copy(alpha = 0.75f), fontSize = 28.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = { save() }) { Text(s["save"]) } },
        dismissButton = { TextButton(onClick = { fx = 0f; fy = 0f }) { Text(s["pbg_position_reset"]) } }
    )
}
