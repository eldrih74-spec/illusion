package com.illusion.messenger.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Brush
import com.illusion.messenger.ui.icons.Ic
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.rememberCoroutineScope
import com.illusion.messenger.data.Avatars
import com.illusion.messenger.media.Images
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.theme.LocalAppTheme

// ============================== Контакты ==============================
@Composable
fun ContactsScreen(nav: Nav) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val contacts = store.peers.filter { it.contact }.distinctBy { it.id }.sortedWith(
        compareByDescending<com.illusion.messenger.data.Peer> { store.online[it.id] == true }.thenBy { it.name.lowercase() })

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["tab_contacts"])
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                SettingsItem(Ic.PersonAdd, s["new_chat"]) { nav.go(Screen.NewChat) }
                SettingsItem(Ic.Group, s["new_group"]) { nav.go(Screen.NewGroup) }
                Spacer(Modifier.height(6.dp))
            }
            if (contacts.isEmpty()) item {
                Column(
                    Modifier.fillMaxWidth().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Ic.Groups,
                        null,
                        tint = Color(t.accent).copy(alpha = 0.7f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        s["no_contacts"],
                        color = Color(t.secondary),
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { nav.go(Screen.NewChat) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(t.accent))
                    ) {
                        Icon(Ic.PersonAdd, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s["new_chat"])
                    }
                }
            }
            items(contacts, key = { it.id }) { p ->
                val online = store.online[p.id] == true
                Row(
                    Modifier.roundedRow().clickable { nav.go(Screen.Chat(p.id)) }.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.clip(CircleShape).clickable { nav.go(Screen.UserProfile(p.id)) }) { Avatar(p.name, p.id, 46.dp, online) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (p.verified) " ✔" else "", color = Color(t.text), fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (online) s["online"] else s["offline"], color = Color(if (online) t.accent else t.secondary), fontSize = 13.sp)
                    }
                }
            }
            item { Spacer(Modifier.height(LocalBottomInset.current)) }
        }
    }
}

// ============================== Профиль ==============================
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(nav: Nav) {
    val app = IllusionApp.instance
    val store = app.store
    val node = app.node
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(store.myName) }
    var avatarMenu by remember { mutableStateOf(false) }
    var showBadgePicker by remember { mutableStateOf(false) }
    var showBgPicker by remember { mutableStateOf(false) }
    var showNameEdit by remember { mutableStateOf(false) }
    var avatarBusy by remember { mutableStateOf(false) }
    val hasAvatar = (Avatars.version[store.myId] ?: 0).let { Avatars.has(store.myId) }

    // Видео-аватарка
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoDur by remember { mutableLongStateOf(0L) }
    var videoStart by remember { mutableLongStateOf(0L) }
    var videoThumb by remember { mutableStateOf<ImageBitmap?>(null) }
    var videoBusy by remember { mutableStateOf(false) }
    var videoProgress by remember { mutableFloatStateOf(0f) }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { videoDur = 0L; videoStart = 0L; videoThumb = null; videoUri = uri }
    }
    LaunchedEffect(videoUri) {
        val u = videoUri ?: return@LaunchedEffect
        videoDur = withContext(Dispatchers.IO) { Avatars.videoDurationMs(ctx, u) }
        if (videoDur <= 0L) { toast(ctx, s["video_failed"]); videoUri = null }
    }
    LaunchedEffect(videoUri, videoStart) {
        val u = videoUri ?: return@LaunchedEffect
        delay(250)        // пока двигают ползунок — не дёргаем декодер на каждый шаг
        videoThumb = withContext(Dispatchers.IO) { Avatars.videoFrame(ctx, u, videoStart, 320)?.asImageBitmap() }
    }

    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            avatarBusy = true
            val ok = withContext(Dispatchers.IO) {
                val sq = Images.loadSquare(ctx, uri, Avatars.SIZE) ?: return@withContext false
                val jpg = ByteArrayOutputStream().also { sq.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                Avatars.save(store.myId, jpg)
            }
            avatarBusy = false
            if (ok) { node.broadcastAvatar(); toast(ctx, s["avatar_saved"]) } else toast(ctx, s["photo_failed"])
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // Шапка профиля: большой аватар на фоне основного цвета
        // Шапка профиля: на фоне теперь только сам фон (картинка/видео/узор) и маленькая кнопка меню в углу —
        // аватар, имя и статус вынесены ниже, под фон, чтобы ничего не перекрывало выбранную картинку.
        // Тап по фону плавно «раскрывает» его (шапка вырастает пружиной), повторный тап — сворачивает.
        var bgExpanded by remember { mutableStateOf(false) }
        val bgHeight by animateDpAsState(if (bgExpanded) 520.dp else 300.dp,
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "profileBgExpand")
        ProfileBackdrop(store.myId, Modifier.fillMaxWidth().height(bgHeight)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { bgExpanded = !bgExpanded }) {
            // Мягкое затемнение снизу — чтобы аватар и имя читались на любой картинке.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(180.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
            var profileMenu by remember { mutableStateOf(false) }
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(40.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f))
                    .clickable { profileMenu = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(Ic.Menu, null, tint = Color.White, modifier = Modifier.size(20.dp))
                DropdownMenu(expanded = profileMenu, onDismissRequest = { profileMenu = false }) {
                    DropdownMenuItem(text = { Text(s["my_name"]) }, leadingIcon = { Icon(Ic.Edit, null) },
                        onClick = { profileMenu = false; name = store.myName; showNameEdit = true })
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    val myAnim = rememberAnimAvatar(store.myId)
                    val myPhoto = if (myAnim == null) Avatars.image(store.myId) else null
                    var viewingAvatar by remember { mutableStateOf(false) }
                    Box(Modifier.clip(CircleShape).combinedClickable(
                        enabled = !avatarBusy,
                        onClick = { avatarMenu = true },
                        onLongClick = { if (myAnim != null || myPhoto != null) viewingAvatar = true }
                    )) {
                        Avatar(store.myName, store.myId, 96.dp)
                    }
                    if (viewingAvatar) AvatarViewerDialog(myAnim, myPhoto) { viewingAvatar = false }
                    // Значок камеры: подсказка, что фото можно сменить
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape)
                            .background(Color(t.accent)).border(2.dp, Color(t.background), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarBusy) CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                        else Icon(Ic.PhotoCamera, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = avatarMenu, onDismissRequest = { avatarMenu = false }) {
                        DropdownMenuItem(text = { Text(s["avatar_change"]) }, leadingIcon = { Icon(Ic.PhotoCamera, null) },
                            onClick = {
                                avatarMenu = false
                                pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                        DropdownMenuItem(text = { Text(s["avatar_video"]) }, leadingIcon = { Icon(Ic.Videocam, null) },
                            onClick = {
                                avatarMenu = false
                                pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            })
                        if (hasAvatar) DropdownMenuItem(text = { Text(s["avatar_remove"], color = Color(0xFFE53935)) },
                            leadingIcon = { Icon(Ic.Delete, null, tint = Color(0xFFE53935)) },
                            onClick = {
                                avatarMenu = false
                                Avatars.remove(store.myId); node.broadcastAvatar()
                            })
                        DropdownMenuItem(text = { Text(s["name_badge"]) }, leadingIcon = { Icon(Ic.EmojiEmotions, null) },
                            onClick = { avatarMenu = false; showBadgePicker = true })
                        DropdownMenuItem(text = { Text(s["profile_bg"]) }, leadingIcon = { Icon(Ic.Wallpaper, null) },
                            onClick = { avatarMenu = false; showBgPicker = true })
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(store.myName, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    NameBadge(store.myId, 26.dp)
                }
                Text(
                    if (node.relay.status == "online") s["relay_online"] else s["tab_profile_local"],
                    color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        SectionHeader(s["network"])
        SettingsItem(Ic.Wifi, s["my_address"],
            node.myAddresses().joinToString(", ") { "$it:${P2PNode.PORT}" }.ifEmpty { s["no_network"] }) {}
        SettingsItem(Ic.Public, s["relay_server"],
            node.relayUrl.ifEmpty { s["relay_off"] }) { nav.go(Screen.Settings) }

        Spacer(Modifier.height(LocalBottomInset.current + 16.dp))
    }

    videoUri?.let { vu ->
        AlertDialog(
            onDismissRequest = { if (!videoBusy) videoUri = null },
            title = { Text(s["video_avatar"]) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.size(160.dp).clip(CircleShape).background(Color(t.bubbleIn)), contentAlignment = Alignment.Center) {
                        val th = videoThumb
                        if (th != null) Image(th, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(s["video_avatar_hint"], color = Color(t.secondary), fontSize = 13.sp, textAlign = TextAlign.Center)
                    val maxStart = (videoDur - Avatars.ANIM_MS).coerceAtLeast(0L)
                    if (maxStart > 0L) {
                        Slider(
                            value = videoStart.toFloat().coerceIn(0f, maxStart.toFloat()),
                            onValueChange = { videoStart = it.toLong() },
                            valueRange = 0f..maxStart.toFloat(),
                            enabled = !videoBusy
                        )
                        Text(formatDuration(videoStart) + " – " + formatDuration(minOf(videoStart + Avatars.ANIM_MS, videoDur)),
                            color = Color(t.text), fontSize = 13.sp)
                    }
                    if (videoBusy) {
                        Spacer(Modifier.height(8.dp))
                        Text(s["processing"] + " " + (videoProgress * 100).toInt() + "%", color = Color(t.accent), fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !videoBusy && videoDur > 0L, onClick = {
                    scope.launch {
                        videoBusy = true; videoProgress = 0f
                        val ok = withContext(Dispatchers.IO) {
                            val data = Avatars.encodeVideo(ctx, vu, videoStart) { p ->
                                store.ui { videoProgress = p }
                            } ?: return@withContext false
                            Avatars.saveAnim(store.myId, data)
                        }
                        videoBusy = false
                        if (ok) { videoUri = null; node.broadcastAvatar(); toast(ctx, s["avatar_saved"]) }
                        else toast(ctx, s["video_failed"])
                    }
                }) { Text(s["save"]) }
            },
            dismissButton = { TextButton(enabled = !videoBusy, onClick = { videoUri = null }) { Text(s["cancel"]) } }
        )
    }
    if (showBadgePicker) BadgePickerDialog(store.myId, onDismiss = { showBadgePicker = false; node.broadcastBadge() })
    if (showBgPicker) ProfileBgPickerDialog(store.myId, onDismiss = { showBgPicker = false; node.broadcastProfileBg() })
    if (showNameEdit) AlertDialog(
        onDismissRequest = { showNameEdit = false },
        title = { Text(s["my_name"]) },
        text = {
            OutlinedTextField(name, { name = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            TextButton(onClick = {
                store.setName(name.trim()); node.broadcastName(); showNameEdit = false; toast(ctx, s["save"] + " \u2713")
            }) { Text(s["save"]) }
        },
        dismissButton = { TextButton(onClick = { showNameEdit = false }) { Text(s["cancel"]) } }
    )
}
