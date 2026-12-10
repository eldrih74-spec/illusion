package com.illusion.messenger.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Brush
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.MsgKind
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.Images
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.security.Identity
import com.illusion.messenger.theme.IllusionMaterialTheme
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.ui.icons.Ic
import kotlinx.coroutines.delay
import java.io.File

/** Профиль собеседника — как в Telegram: аватар, статус, быстрые действия, безопасность, медиа, общие группы. */
@Composable
fun UserProfileScreen(nav: Nav, peerId: String) {
    // В цветах оформления этого чата, если оно задано
    IllusionMaterialTheme(IllusionApp.instance.themes.themeFor(peerId)) { UserProfileBody(nav, peerId) }
}

@Composable
private fun UserProfileBody(nav: Nav, peerId: String) {
    val app = IllusionApp.instance
    val store = app.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val peer = store.peer(peerId)
    val name = peer?.name ?: "?"
    val online = store.online[peerId] == true
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val typing = (store.typing[peerId] ?: 0L) > now - 5000
    var showTimer by remember { mutableStateOf(false) }
    var showSound by remember { mutableStateOf(false) }
    var showMute by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    // Значок и фон профиля собеседник теперь настраивает только у себя — здесь их больше не выбрать.
    var showPeerDecoration by remember { mutableStateOf(false) }
    var viewer by remember { mutableStateOf<File?>(null) }
    var viewerSecure by remember { mutableStateOf(false) }
    var pendingVideo by remember { mutableStateOf(false) }

    val callPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.RECORD_AUDIO] != true) { toast(ctx, s["mic_permission"]); return@rememberLauncherForActivityResult }
        app.calls.startCall(peerId, pendingVideo && res[Manifest.permission.CAMERA] == true) { toast(ctx, s[it]) }
    }
    fun call(video: Boolean) {
        pendingVideo = video
        callPerms.launch(if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA) else arrayOf(Manifest.permission.RECORD_AUDIO))
    }

    val photos = store.messages.filter { it.peerId == peerId && it.kind == MsgKind.PHOTO && it.file != null }.takeLast(12).reversed()
    val commonGroups = store.groups.filter { !it.left && peerId in it.members }
    val chatSound = Notifier.chatSound(ctx, peerId)
    val timer = peer?.disappearSec ?: 0

    Column(Modifier.fillMaxSize().background(Color(t.background)).verticalScroll(rememberScrollState())) {
        // ---------- Шапка ----------
        // Шапка: на фоне только сам фон и маленькие кнопки «назад»/«меню» в углах —
        // аватар, имя, статус и быстрые действия вынесены ниже, чтобы не перекрывать фон.
        // Тап по фону плавно «раскрывает» его (шапка вырастает пружиной), повторный тап — сворачивает.
        var bgExpanded by remember { mutableStateOf(false) }
        val bgHeight by animateDpAsState(if (bgExpanded) 520.dp else 300.dp,
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow), label = "profileBgExpand")
        ProfileBackdrop(peerId, Modifier.fillMaxWidth().height(bgHeight).clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { bgExpanded = !bgExpanded }) {
            // Мягкое затемнение снизу — чтобы аватар и имя читались на любой картинке.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(180.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))))
            IconButton(onClick = { nav.back() }, modifier = Modifier.padding(4.dp)) {
                Icon(Ic.ArrowBack, null, tint = Color.White)
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                IconButton(onClick = { showHeaderMenu = true }, modifier = Modifier.padding(4.dp)) {
                    Icon(Ic.MoreVert, null, tint = Color.White)
                }
                DropdownMenu(expanded = showHeaderMenu, onDismissRequest = { showHeaderMenu = false }) {
                    DropdownMenuItem(text = { Text(s["peer_decoration"]) }, onClick = { showHeaderMenu = false; showPeerDecoration = true })
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(name, peerId, 112.dp, online, fullScreenView = true)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name + if (peer?.verified == true) " ✔" else "", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                    NameBadge(peerId, 26.dp)
                }
                if (typing) ActivityLine(peerId, false, s, Color.White, 14.sp)
                else Text(if (online) s["online"] else s["offline"],
                    color = if (online) Color(t.accent) else Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Быстрые действия
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickAction(Ic.ChatBubble, s["write"], Modifier.weight(1f)) { nav.back(); if (nav.top != Screen.Chat(peerId)) nav.go(Screen.Chat(peerId)) }
                    QuickAction(Ic.Call, s["audio_call"], Modifier.weight(1f)) { call(false) }
                    QuickAction(Ic.Videocam, s["video_call"], Modifier.weight(1f)) { call(true) }
                    val muted = Notifier.isMuted(peerId)
                    QuickAction(if (muted) Ic.NotificationsOff else Ic.Notifications, if (muted) s["unmute_short"] else s["mute_short"], Modifier.weight(1f)) {
                        if (muted) { Notifier.unmute(ctx, peerId); toast(ctx, s["unmute_done"]) } else showMute = true
                    }
                }
        }

        // ---------- Сведения ----------
        SectionHeader(s["info"])
        InfoRow(s["id_label"], peerId, mono = true) { copyToClipboard(ctx, peerId); toast(ctx, s["copied"]) }
        val addr = peer?.host?.takeIf { !it.startsWith("bt:") }?.let { h -> "$h:${peer?.port}" }
        if (addr != null) InfoRow(s["address_label"], addr, mono = true) { copyToClipboard(ctx, addr); toast(ctx, s["copied"]) }

        // ---------- Безопасность ----------
        SectionHeader(s["safety_code"])
        val ik = peer?.identityKey
        val ikBytes = ik?.let { P2PNode.tryUnb64(it) }
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Color(t.bubbleIn)).padding(14.dp)) {
            if (ikBytes != null) {
                Text(Identity.safetyCode(app.identity.publicKey, ikBytes), color = Color(t.text),
                    fontSize = 18.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(s["safety_hint"], color = Color(t.secondary), fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                if (peer?.verified == true) Text("✔ " + s["verified"], color = Color(0xFF43A047), fontWeight = FontWeight.SemiBold)
                else Button(onClick = { store.updatePeer(peerId) { it.copy(verified = true) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(t.accent))) { Text(s["mark_verified"]) }
            } else Text(s["not_connected"], color = Color(t.secondary))
            if (store.keyWarnings.containsKey(peerId))
                Text("⚠️ " + s["key_changed"], color = Color(0xFFE53935), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }

        // ---------- Настройки чата ----------
        SectionHeader(s["chat_settings"])
        MuteItem(peerId) { showMute = true }
        SettingsItem(Ic.MusicNote, s["chat_sound"], chatSound?.let { Notifier.soundLabel(it, s) } ?: s["sound_as_app"]) { showSound = true }
        SettingsItem(Ic.Palette, s["chat_look"], if (app.themes.look(peerId).isDefault) s["as_app"] else app.themes.themeFor(peerId).name) {
            nav.go(Screen.ChatLook(peerId))
        }
        SettingsItem(Ic.Timer, s["disappearing"], s[TIMER_OPTIONS.firstOrNull { it.first == timer }?.second ?: "timer_off"]) { showTimer = true }

        // ---------- Медиа ----------
        if (photos.isNotEmpty()) {
            SectionHeader(s["media"] + " · " + photos.size)
            val rows = photos.chunked(3)
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { m ->
                            val f = store.media(m.file!!)
                            val img = remember(m.file) { Images.load(f, 360) }
                            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color(t.bubbleIn))
                                .clickable { viewer = f; viewerSecure = m.expiresAt > 0 }) {
                                if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // ---------- Общие группы ----------
        if (commonGroups.isNotEmpty()) {
            SectionHeader(s["common_groups"] + " · " + commonGroups.size)
            commonGroups.forEach { g ->
                Row(Modifier.roundedRow().clickable { nav.go(Screen.Chat(g.id)) }.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Avatar(g.name, g.id, 42.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(g.name, color = Color(t.text), fontWeight = FontWeight.SemiBold)
                        Text(s["members_count"] + ": " + g.members.size, color = Color(t.secondary), fontSize = 13.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    viewer?.let { f -> PhotoViewer(f, secure = viewerSecure) { viewer = null; viewerSecure = false } }
    if (showSound) ChatSoundDialog(peerId, onDismiss = { showSound = false })
    if (showMute) MuteDialog(peerId, onDismiss = { showMute = false })
    if (showPeerDecoration) PeerDecorationDialog(peerId, onDismiss = { showPeerDecoration = false })
    if (showTimer) AlertDialog(
        onDismissRequest = { showTimer = false },
        confirmButton = { TextButton(onClick = { showTimer = false }) { Text(s["ok"]) } },
        title = { Text(s["disappearing"]) },
        text = {
            Column {
                TIMER_OPTIONS.forEach { (sec, label) ->
                    Row(Modifier.fillMaxWidth().clickable { app.node.setTimer(peerId, sec); showTimer = false },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = timer == sec, onClick = { app.node.setTimer(peerId, sec); showTimer = false })
                        Text(s[label])
                    }
                }
            }
        }
    )
}

/** Кнопка быстрого действия под аватаром: значок и подпись в полупрозрачной плашке. */
@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color(t.accent).copy(alpha = 0.14f)).clickable(onClick = onClick)
        .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Color(t.accent), modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color(t.text), fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun InfoRow(label: String, value: String, mono: Boolean = false, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Column(Modifier.roundedRow().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(value, color = Color(t.text), fontSize = if (mono) 13.sp else 15.sp, fontFamily = if (mono) FontFamily.Monospace else null)
        Text(label, color = Color(t.secondary), fontSize = 12.sp)
    }
}
