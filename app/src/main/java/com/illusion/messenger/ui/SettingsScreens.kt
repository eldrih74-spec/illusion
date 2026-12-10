package com.illusion.messenger.ui

import androidx.compose.ui.text.font.FontFamily
import com.illusion.messenger.ui.icons.Ic
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.border
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import com.illusion.messenger.backup.Backup
import com.illusion.messenger.data.Avatars
import com.illusion.messenger.media.Images
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.BuildConfig
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.BaseStrings
import com.illusion.messenger.i18n.Lang
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.theme.IllusionTheme
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.update.UpdateChecker
import com.illusion.messenger.theme.SeasonalTheme
import com.illusion.messenger.theme.SeasonalThemes
import com.illusion.messenger.update.UpdateResult
import kotlinx.coroutines.launch
import com.illusion.messenger.service.IllusionService
import java.util.UUID


@Composable
fun SettingsScreen(nav: Nav) {
    val app = IllusionApp.instance
    val store = app.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(store.myName) }
    var showFolders by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["settings"], onBack = if (nav.stack.size > 1) ({ nav.back() }) else null)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().background(Color(t.primary)).clickable { nav.tab(Screen.Profile) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Avatar(store.myName, store.myId, 64.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(store.myName, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("ID: ${store.myId.take(8)}", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }

            // «Мой ID для связи через интернет» — полный ID с копированием (из профиля убран, живёт только здесь).
            SectionHeader(s["my_id"])
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Color(t.bubbleIn)).padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(store.myId, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Color(t.text), modifier = Modifier.weight(1f))
                IconButton(onClick = { copyToClipboard(ctx, store.myId); toast(ctx, s["copied"]) }) {
                    Icon(Ic.ContentCopy, null, tint = Color(t.accent))
                }
            }
            Text(s["my_id_hint"], color = Color(t.secondary), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))

            Spacer(Modifier.height(12.dp))
            SettingsCard {
                CategoryRow(Ic.Wifi, s["network"],
                    app.node.myAddresses().joinToString(", ") { "$it:${P2PNode.PORT}" }.ifEmpty { s["no_network"] }) { nav.go(Screen.SettingsNetwork) }
                SettingsCardDivider()
                CategoryRow(Ic.Palette, s["appearance"], app.themes.current.name + " · " + app.langs.current.name) { nav.go(Screen.SettingsAppearance) }
                SettingsCardDivider()
                CategoryRow(Ic.EmojiEmotions, s["emoji_stickers"],
                    s["my_emoji"] + ": " + store.emojis.size + " · " + s["stickers"] + ": " + store.packs.size) { nav.go(Screen.SettingsContent) }
            }
            Spacer(Modifier.height(12.dp))
            SettingsCard {
                CategoryRow(Ic.Notifications, s["notifications_bg"], if (IllusionService.enabled(ctx)) s["pin_on"] else s["pin_off"]) { nav.go(Screen.SettingsNotifications) }
                SettingsCardDivider()
                CategoryRow(Ic.Lock, s["privacy"], if (app.lock.enabled) s["pin_on"] else s["pin_off"]) { nav.go(Screen.SettingsPrivacy) }
                SettingsCardDivider()
                CategoryRow(Ic.Folder, s["chat_folders"], if (store.foldersEnabled) s["pin_on"] else s["pin_off"]) { showFolders = true }
                SettingsCardDivider()
                SwitchItem(Ic.Pin, s["favorites_pinned"], s["favorites_pinned_hint"], store.favoritesPinned) { store.updateFavoritesPinned(it) }
                SettingsCardDivider()
                SwitchItem(Ic.Palette, s["dyn_accent"], s["dyn_accent_hint"], app.themes.dynamicAccentEnabled) { app.themes.updateDynamicAccentEnabled(it) }
                SettingsCardDivider()
                CategoryRow(Ic.Info, s["about"], BuildConfig.VERSION_NAME) { nav.go(Screen.SettingsAbout) }
            }
            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }
    // Управление папками чатов прямо из настроек (как в Телеграм) — тот же диалог,
    // что открывается из меню (⋮) списка чатов; здесь он без выбора активной папки (onSelectFolder = null).
    if (showFolders) FolderManagementDialog(selectedFolder = null, onSelectFolder = null, onDismiss = { showFolders = false })
}

/** Строка-категория с шевроном — открывает подэкран настроек. */
@Composable
fun CategoryRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Row(
        Modifier.roundedRow().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color(t.text), fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = Color(t.secondary), fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Icon(Ic.ChevronRight, null, tint = Color(t.secondary))
    }
}

// ============================== Сеть ==============================
@Composable
fun SettingsNetworkScreen(nav: Nav) {
    val app = IllusionApp.instance
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["network"], onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SettingsItem(Ic.Wifi, s["my_address"],
                app.node.myAddresses().joinToString(", ") { "$it:${P2PNode.PORT}" }.ifEmpty { s["no_network"] }) {}

            var stun by remember { mutableStateOf(app.calls.useStun) }
            SwitchItem(Ic.Public, s["stun"], s["stun_hint"], stun) { v -> stun = v; app.calls.useStun = v }
            var relay by remember { mutableStateOf(app.node.relayEnabled) }
            SwitchItem(Ic.Groups, s["relay"], s["relay_hint"], relay) { v -> relay = v; app.node.relayEnabled = v }

            var relayUrl by remember { mutableStateOf(app.node.relayUrl) }
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(relayUrl, { relayUrl = it.take(200) }, label = { Text(s["relay_server"]) },
                    placeholder = { Text("illusion-relay.onrender.com") }, singleLine = true, modifier = Modifier.weight(1f))
                IconButton(onClick = { app.node.relayUrl = relayUrl.trim(); toast(ctx, s["save"] + " ✓") }) {
                    Icon(Ic.Check, null, tint = Color(t.accent))
                }
            }
            val rs = app.node.relay.status
            Text(
                s["relay_server_hint"] + "\n" + when (rs) {
                    "online" -> s["relay_online"]
                    "off" -> s["relay_off"]
                    "connecting" -> s["relay_connecting"]
                    else -> s["relay_error"] + " " + rs.removePrefix("error: ")
                },
                color = if (rs == "online") Color(0xFF4CAF50) else Color(t.secondary), fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }
}

// ============================== Уведомления и фон ==============================
@Composable
fun SettingsNotificationsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    var bg by remember { mutableStateOf(IllusionService.enabled(ctx)) }
    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["notifications_bg"], onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            NotificationSoundItem()
            SwitchItem(Ic.Notifications, s["bg_mode"], s["bg_mode_hint"], bg) { v ->
                bg = v; IllusionService.setEnabled(ctx, v)
            }
            SettingsItem(Ic.BatteryAlert, s["battery"], s["battery_hint"]) {
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            }

            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }
}

// ============================== Оформление ==============================
/** Карточка-контейнер для группировки пунктов настроек. */
@Composable
fun SettingsCard(content: @Composable () -> Unit) {
    val t = LocalAppTheme.current
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color(t.bubbleIn).copy(alpha = if (t.dark) 0.55f else 0.72f),
        border = BorderStroke(0.5.dp, Color(t.text).copy(alpha = 0.06f))
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            content()
        }
    }
}

@Composable
fun SettingsCardDivider() {
    val t = LocalAppTheme.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp, end = 14.dp),
        thickness = 0.5.dp,
        color = Color(t.text).copy(alpha = 0.08f)
    )
}

/** Живое мини-превью чата для экрана «Оформление». */
@Composable
private fun ChatPreviewCard() {
    val app = IllusionApp.instance
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val wpFile = app.themes.wallpaperFile()
    val wp = remember(wpFile?.absolutePath) { wpFile?.let { Images.load(it, 1080) } }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(t.chatBg))
            .border(0.5.dp, Color(t.text).copy(alpha = 0.08f), RoundedCornerShape(18.dp))
    ) {
        if (wp != null) {
            Image(
                bitmap = wp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            if (app.themes.wallpaperDim > 0f) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = app.themes.wallpaperDim)))
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp),
                color = Color(t.bubbleIn),
                shadowElevation = 0.5.dp
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(s["preview_hi"], color = Color(t.text), fontSize = 14.sp)
                    Text("12:34", color = Color(t.secondary), fontSize = 10.sp, modifier = Modifier.align(Alignment.End))
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                    color = Color(t.bubbleOut),
                    shadowElevation = 0.5.dp
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(s["preview_reply"], color = Color(t.text), fontSize = 14.sp)
                        Text(
                            "12:35 " + app.themes.checkIcon + app.themes.checkIcon,
                            color = Color(t.accent),
                            fontSize = 10.sp,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAppearanceScreen(nav: Nav) {
    val app = IllusionApp.instance
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val wpLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { Images.compressPhoto(ctx, uri, 1920) }
            if (b != null) app.themes.setWallpaper(b) else toast(ctx, s["photo_failed"])
        }
    }
    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["appearance"], onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ChatPreviewCard()
            SettingsCard {
                SettingsItem(Ic.Palette, s["themes"], app.themes.current.name) { nav.go(Screen.Themes) }
                SettingsCardDivider()
                SettingsItem(Ic.Language, s["languages"], app.langs.current.name) { nav.go(Screen.Languages) }
                SettingsCardDivider()
                IconStyleItem()
                SettingsCardDivider()
                TitleIdleAnimItem()
            }
            Spacer(Modifier.height(12.dp))
            SettingsCard {
                SwitchItem(Ic.EmojiEmotions, s["noto_emoji"], s["noto_emoji_hint"], NotoEmoji.volumetric) { NotoEmoji.volumetric = it }
                if (NotoEmoji.volumetric) {
                    SettingsCardDivider()
                    SwitchItem(Ic.Palette, s["own_emoji"], s["own_emoji_hint"], NotoEmoji.own) { NotoEmoji.own = it }
                    SettingsCardDivider()
                    SwitchItem(Ic.Movie, s["noto_anim"], s["noto_anim_hint"], NotoEmoji.animated) { NotoEmoji.animated = it }
                }
                SettingsCardDivider()
                SwitchItem(Ic.Movie, s["anim_avatars"], s["anim_avatars_hint"], Avatars.animate) { Avatars.animate = it }
            }
            Spacer(Modifier.height(12.dp))
            SettingsCard {
                SettingsItem(Ic.Wallpaper, s["wallpaper"], if (app.themes.wallpaper != null) "✓" else null) {
                    wpLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                if (app.themes.wallpaper != null) {
                    SettingsCardDivider()
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(s["dim"], color = Color(t.text))
                        Spacer(Modifier.width(12.dp))
                        Slider(value = app.themes.wallpaperDim, onValueChange = { app.themes.setDim(it) },
                            valueRange = 0f..0.8f, modifier = Modifier.weight(1f))
                    }
                    TextButton(onClick = { app.themes.removeWallpaper() }, modifier = Modifier.padding(start = 8.dp)) {
                        Text(s["remove_wallpaper"], color = Color(0xFFE53935))
                    }
                }
            }

            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }
}

// ============================== Смайлики и стикеры ==============================
@Composable
fun SettingsContentScreen(nav: Nav) {
    val app = IllusionApp.instance
    val store = app.store
    val s = LocalStrings.current
    var showCheckIcons by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["emoji_stickers"], onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SettingsItem(Ic.EmojiEmotions, s["my_emoji"], "${store.emojis.size}") { nav.go(Screen.EmojiManager) }
            SettingsItem(Ic.Collections, s["stickers"], "${store.packs.size}") { nav.go(Screen.StickerManager) }
            SettingsItem(Ic.Check, s["check_icons"], app.themes.checkIcon + " " + app.themes.checkIcon) { showCheckIcons = true }

            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }
    if (showCheckIcons) CheckIconsPickerDialog(onDismiss = { showCheckIcons = false })
}

// ============================== Конфиденциальность ==============================
@Composable
fun SettingsPrivacyScreen(nav: Nav) {
    val app = IllusionApp.instance
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pinDialog by remember { mutableStateOf(false) }
    var backupMode by remember { mutableStateOf<String?>(null) }   // "export" | "import"
    var backupUri by remember { mutableStateOf<Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) { backupUri = uri; backupMode = "export" }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { backupUri = uri; backupMode = "import" }
    }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["privacy"], onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SettingsItem(Ic.Password, s["pin_code"], if (app.lock.enabled) s["pin_on"] else s["pin_off"]) { pinDialog = true }
            SwitchItem(Ic.VisibilityOff, s["secure_screen"], s["secure_hint"], app.lock.secure) { app.lock.updateSecure(it) }
            SettingsItem(Ic.Backup, s["backup_export"], s["backup_hint"]) {
                val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                exportLauncher.launch("illusion-backup-$date.illb")
            }
            SettingsItem(Ic.Restore, s["backup_import"]) { importLauncher.launch(arrayOf("*/*")) }

            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }

    if (pinDialog) PinDialog { pinDialog = false }

    val mode = backupMode
    val uri = backupUri
    if (mode != null && uri != null) {
        var pw by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        val exporting = mode == "export"
        AlertDialog(
            onDismissRequest = { if (!busy) backupMode = null },
            title = { Text(if (exporting) s["backup_export"] else s["backup_import"]) },
            text = {
                Column {
                    Text(if (exporting) s["backup_hint"] else s["restore_confirm"], fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(pw, { pw = it }, label = { Text(s["password"]) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    if (busy) Text(s["please_wait"], color = Color(t.secondary))
                    err?.let { Text(it, color = Color(0xFFE53935)) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    if (exporting && pw.length < 6) { err = s["password_short"]; return@TextButton }
                    busy = true; err = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) {
                            runCatching { if (exporting) Backup.export(ctx, uri, pw) else Backup.restore(ctx, uri, pw) }
                        }
                        busy = false
                        if (r.isSuccess) {
                            backupMode = null
                            if (exporting) toast(ctx, s["backup_done"]) else Backup.restartApp(ctx)
                        } else {
                            err = if (exporting) s["backup_failed"] + ": " + r.exceptionOrNull()?.message else s["restore_bad"]
                        }
                    }
                }) { Text(s["ok"]) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { backupMode = null }) { Text(s["cancel"]) } }
        )
    }
}

// ============================== О приложении ==============================
@Composable
fun SettingsAboutScreen(nav: Nav) {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<UpdateResult.Available?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["about"], onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SettingsItem(Ic.SystemUpdate, s["check_updates"] + if (checking) " …" else "",
                s["version"] + " " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")") {
                if (checking) return@SettingsItem
                checking = true
                scope.launch {
                    when (val r = UpdateChecker.check()) {
                        is UpdateResult.Available -> update = r
                        UpdateResult.UpToDate -> toast(ctx, s["up_to_date"])
                        is UpdateResult.Failed -> toast(ctx, s["update_failed"] + ": " + r.message)
                    }
                    checking = false
                }
            }
            Text(s["emoji_credit"], color = Color(t.secondary), fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            Spacer(Modifier.height(24.dp + LocalBottomInset.current))
        }
    }

    update?.let { u ->
        AlertDialog(
            onDismissRequest = { if (!downloading) update = null },
            title = { Text(s["update_available"] + ": " + u.version) },
            text = {
                Column {
                    Text(u.notes.take(800))
                    if (downloading) {
                        Spacer(Modifier.height(10.dp))
                        Text(s["downloading_update"], color = Color(t.secondary), fontSize = 13.sp)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(progress = { downloadProgress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !downloading, onClick = {
                    if (u.apkUrl != null) {
                        downloading = true; downloadProgress = 0f
                        scope.launch {
                            val file = UpdateChecker.downloadApk(ctx, u.apkUrl) { p -> downloadProgress = p }
                            downloading = false
                            if (file != null && UpdateChecker.install(ctx, file)) {
                                update = null
                                toast(ctx, s["install_permission_hint"])
                            } else toast(ctx, s["update_download_failed"])
                        }
                    } else {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url))) }
                        update = null
                    }
                }) { Text(if (u.apkUrl != null) s["download_install"] else s["open_release_page"]) }
            },
            dismissButton = {
                TextButton(enabled = !downloading, onClick = { update = null }) { Text(s["cancel"]) }
            }
        )
    }
}

@Composable
fun PinDialog(onDismiss: () -> Unit) {
    val lock = IllusionApp.instance.lock
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var cur by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val digits = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
    fun clean(v: String) = v.filter { it.isDigit() }.take(8)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(s["pin_code"]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (lock.enabled) OutlinedTextField(cur, { cur = clean(it) }, label = { Text(s["current_pin"]) }, singleLine = true,
                    enabled = !busy, visualTransformation = PasswordVisualTransformation(), keyboardOptions = digits)
                OutlinedTextField(p1, { p1 = clean(it) }, label = { Text(s["new_pin"]) }, singleLine = true,
                    enabled = !busy, visualTransformation = PasswordVisualTransformation(), keyboardOptions = digits)
                OutlinedTextField(p2, { p2 = clean(it) }, label = { Text(s["repeat_pin"]) }, singleLine = true,
                    enabled = !busy, visualTransformation = PasswordVisualTransformation(), keyboardOptions = digits)
                err?.let { Text(it, color = Color(0xFFE53935)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                if (p1.length !in 4..8) { err = s["pin_invalid"]; return@TextButton }
                if (p1 != p2) { err = s["pin_mismatch"]; return@TextButton }
                busy = true; err = null
                scope.launch {
                    val curOk = withContext(Dispatchers.Default) { !lock.enabled || lock.check(cur) }
                    if (!curOk) { busy = false; err = s["wrong_pin"]; return@launch }
                    withContext(Dispatchers.Default) { lock.setPin(p1) }
                    busy = false
                    onDismiss()
                }
            }) { Text(s["save"]) }
        },
        dismissButton = {
            Row {
                if (lock.enabled) TextButton(enabled = !busy, onClick = {
                    busy = true; err = null
                    scope.launch {
                        val curOk = withContext(Dispatchers.Default) { lock.check(cur) }
                        if (curOk) {
                            withContext(Dispatchers.Default) { lock.disable() }
                            busy = false
                            onDismiss()
                        } else {
                            busy = false
                            err = s["wrong_pin"]
                        }
                    }
                }) { Text(s["disable_pin"], color = Color(0xFFE53935)) }
                TextButton(enabled = !busy, onClick = onDismiss) { Text(s["cancel"]) }
            }
        }
    )
}


@Composable
fun ThemesScreen(nav: Nav) {
    // Экран со списком тем: квадратные превью с закруглёнными углами (как в Telegram) вместо плоских строк.
    val tm = IllusionApp.instance.themes
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current

    // Радиальное растворение от точки нажатия при смене темы: расширяющийся круг
    // нового акцентного цвета от карточки, на которую нажали, с затуханием.
    val itemCenters = remember { mutableStateMapOf<String, Offset>() }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    var revealCenter by remember { mutableStateOf<Offset?>(null) }
    var revealColor by remember { mutableStateOf(Color.Transparent) }
    val revealProgress = remember { Animatable(0f) }
    val themeRevealScope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOffset = it.boundsInRoot().topLeft }) {
    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["themes"], onBack = { nav.back() }, actions = {
            IconButton(onClick = {
                val th = tm.import(readClipboard(ctx))
                toast(ctx, if (th != null) s["imported"] + ": " + th.name else s["invalid_json"])
            }) { Icon(Ic.ContentPaste, null, tint = Color.White) }
        })
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            gridItems(tm.themes.distinctBy { it.id }, key = { it.id }) { th ->
                Box(Modifier.onGloballyPositioned { itemCenters[th.id] = it.boundsInRoot().center }) {
                ThemeCard(
                    th = th,
                    selected = tm.currentId == th.id,
                    // Превью всегда показывает свою анимацию (как в Telegram), независимо от того, активна ли эта
                    // праздничная тема по дате и выбрана ли она сейчас — иначе в обычный день все карточки стоят на месте.
                    seasonal = SeasonalThemes.all.firstOrNull { it.theme.id == th.id },
                    onSelect = {
                        tm.select(th.id)
                        itemCenters[th.id]?.let { c ->
                            revealColor = Color(th.accent)
                            revealCenter = c - rootOffset
                            themeRevealScope.launch {
                                revealProgress.snapTo(0f)
                                revealProgress.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
                                revealCenter = null
                            }
                        }
                    },
                    onCopy = { copyToClipboard(ctx, tm.export(th)); toast(ctx, s["copied"]) },
                    onEdit = if (!th.builtIn) ({ nav.go(Screen.ThemeEdit(th.id)) }) else null,
                    onDelete = if (!th.builtIn) ({ tm.delete(th.id) }) else null
                )
                }
            }
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
                Button(onClick = {
                    val base = tm.current
                    val nt = base.copy(id = UUID.randomUUID().toString(), name = base.name + " ✎", builtIn = false)
                    tm.save(nt)
                    nav.go(Screen.ThemeEdit(nt.id))
                }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("+ " + s["new_theme"]) }
            }
        }
    }
    revealCenter?.let { center ->
        Canvas(Modifier.fillMaxSize()) {
            val maxR = kotlin.math.max(size.width, size.height) * 1.15f
            drawCircle(color = revealColor, radius = revealProgress.value * maxR, center = center, alpha = (1f - revealProgress.value) * 0.5f)
        }
    }
    }
}

/** Квадратная карточка-превью темы (стиль Telegram): шапка + мини-пузыри переписки + отметка выбранной темы.
 *  Если тема сейчас активная праздничная — внутри превью идёт та же анимация частиц (снег/листья/звёзды и т.п.). */
@Composable
private fun ThemeCard(
    th: IllusionTheme,
    selected: Boolean,
    seasonal: SeasonalTheme?,
    onSelect: () -> Unit,
    onCopy: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .border(if (selected) 2.5.dp else 0.dp, if (selected) Color(th.accent) else Color.Transparent, RoundedCornerShape(18.dp))
                .background(Color(th.chatBg))
                .clickable { onSelect() }
        ) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().height(28.dp).background(Color(th.primary)), contentAlignment = Alignment.CenterStart) {
                    Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (th.icon != null) { Text(th.icon, fontSize = 11.sp); Spacer(Modifier.width(3.dp)) }
                        Text(th.name, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                Column(Modifier.fillMaxWidth().weight(1f).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(th.bubbleIn)).padding(horizontal = 8.dp, vertical = 5.dp)) {
                        Box(Modifier.width(34.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(th.text).copy(alpha = 0.55f)))
                    }
                    Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(10.dp)).background(Color(th.bubbleOut)).padding(horizontal = 8.dp, vertical = 5.dp)) {
                        Box(Modifier.width(26.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(th.text).copy(alpha = 0.55f)))
                    }
                }
            }
            if (seasonal != null) SeasonalParticles(seasonal, modifier = Modifier.matchParentSize(), count = 6, alpha = 0.55f)
            if (selected) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(Color(th.accent)),
                    contentAlignment = Alignment.Center
                ) { Icon(Ic.Check, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(th.name, color = Color(LocalAppTheme.current.text), fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
            IconButton(onClick = onCopy, modifier = Modifier.size(26.dp)) { Icon(Ic.ContentCopy, null, tint = Color(LocalAppTheme.current.secondary), modifier = Modifier.size(14.dp)) }
            if (onEdit != null) IconButton(onClick = onEdit, modifier = Modifier.size(26.dp)) { Icon(Ic.Edit, null, tint = Color(LocalAppTheme.current.secondary), modifier = Modifier.size(14.dp)) }
            if (onDelete != null) IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) { Icon(Ic.Delete, null, tint = Color(LocalAppTheme.current.secondary), modifier = Modifier.size(14.dp)) }
        }
    }
}

private val themeFields = listOf("primary", "accent", "background", "chatBg", "bubbleOut", "bubbleIn", "text", "secondary")

private fun IllusionTheme.color(k: String): Int = when (k) {
    "primary" -> primary; "accent" -> accent; "background" -> background; "chatBg" -> chatBg
    "bubbleOut" -> bubbleOut; "bubbleIn" -> bubbleIn; "text" -> text; else -> secondary
}

private fun IllusionTheme.withColor(k: String, v: Int): IllusionTheme = when (k) {
    "primary" -> copy(primary = v); "accent" -> copy(accent = v); "background" -> copy(background = v)
    "chatBg" -> copy(chatBg = v); "bubbleOut" -> copy(bubbleOut = v); "bubbleIn" -> copy(bubbleIn = v)
    "text" -> copy(text = v); else -> copy(secondary = v)
}

@Composable
fun ThemePreview(th: IllusionTheme) {
    Column(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(12.dp)).background(Color(th.chatBg))) {
        Box(Modifier.fillMaxWidth().height(44.dp).background(Color(th.primary)).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (th.icon != null) { Text(th.icon, fontSize = 16.sp); Spacer(Modifier.width(6.dp)) }
                Text(th.name, color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(th.bubbleIn)).padding(10.dp)) {
                Text("Привет! 👋", color = Color(th.text))
            }
            Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(14.dp)).background(Color(th.bubbleOut)).padding(10.dp)) {
                Text("Иллюзия работает ✨  ✓✓", color = Color(th.text))
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(th.background)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Сообщение", color = Color(th.secondary), modifier = Modifier.weight(1f))
            Box(Modifier.size(24.dp).clip(CircleShape).background(Color(th.accent)))
        }
    }
}

@Composable
fun ThemeEditScreen(nav: Nav, id: String) {
    val tm = IllusionApp.instance.themes
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val orig = tm.themes.firstOrNull { it.id == id }
    if (orig == null) { LaunchedEffect(Unit) { nav.back() }; return }
    var th by remember { mutableStateOf(orig) }
    var picking by remember { mutableStateOf<String?>(null) }
    var pickingIcon by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["theme_editor"], onBack = { nav.back() }, actions = {
            IconButton(onClick = { tm.save(th); tm.select(th.id); nav.back() }) { Icon(Ic.Check, null, tint = Color.White) }
        })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            ThemePreview(th)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(th.name, { th = th.copy(name = it.take(30)) }, label = { Text(s["name"]) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s["dark_theme"], color = Color(t.text), modifier = Modifier.weight(1f))
                Switch(checked = th.dark, onCheckedChange = { th = th.copy(dark = it) })
            }
            Row(
                Modifier.fillMaxWidth().clickable { pickingIcon = true }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(s["theme_icon"], color = Color(t.text))
                    Text(s["theme_icon_hint"], color = Color(t.secondary), fontSize = 12.sp)
                }
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Color(t.bubbleIn)),
                    contentAlignment = Alignment.Center
                ) { if (th.icon != null) Text(th.icon!!, fontSize = 18.sp) else Icon(Ic.Close, null, tint = Color(t.secondary), modifier = Modifier.size(16.dp)) }
            }
            themeFields.forEach { k ->
                Row(
                    Modifier.fillMaxWidth().clickable { picking = k }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s["color_$k"], color = Color(t.text), modifier = Modifier.weight(1f))
                    Text(IllusionTheme.hex(th.color(k)), color = Color(t.secondary), fontSize = 12.sp)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color.Gray).padding(1.dp).clip(CircleShape).background(Color(th.color(k))))
                }
            }
        }
    }
    picking?.let { field ->
        ColorPickerDialog(th.color(field), onDismiss = { picking = null }) { v -> th = th.withColor(field, v); picking = null }
    }
    if (pickingIcon) {
        AlertDialog(
            onDismissRequest = { pickingIcon = false },
            title = { Text(s["theme_icon"]) },
            text = {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { th = th.copy(icon = null); pickingIcon = false }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Ic.Close, null, tint = Color(t.secondary))
                        Spacer(Modifier.width(12.dp))
                        Text(s["theme_icon_none"], color = Color(t.text))
                    }
                    LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.height(260.dp)) {
                        gridItems(STANDARD_EMOJI) { e ->
                            Box(
                                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                    .clickable { th = th.copy(icon = e); pickingIcon = false },
                                contentAlignment = Alignment.Center
                            ) { Text(e, fontSize = 24.sp) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingIcon = false }) { Text(s["close"]) } }
        )
    }
}

// ============================== Языки ==============================
@Composable
fun LanguagesScreen(nav: Nav) {
    val lm = IllusionApp.instance.langs
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    var creating by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["languages"], onBack = { nav.back() }, actions = {
            IconButton(onClick = {
                val l = lm.import(readClipboard(ctx))
                toast(ctx, if (l != null) s["imported"] + ": " + l.name else s["invalid_json"])
            }) { Icon(Ic.ContentPaste, null, tint = Color.White) }
        })
        LazyColumn(Modifier.fillMaxSize()) {
            items(lm.langs.distinctBy { it.code }, key = { it.code }) { l ->
                Row(
                    Modifier.fillMaxWidth().clickable { lm.select(l.code) }.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = lm.currentCode == l.code, onClick = { lm.select(l.code) })
                    Column(Modifier.weight(1f)) {
                        Text(l.name, color = Color(t.text))
                        Text(l.code, color = Color(t.secondary), fontSize = 12.sp)
                    }
                    IconButton(onClick = { copyToClipboard(ctx, lm.export(l)); toast(ctx, s["copied"]) }) {
                        Icon(Ic.ContentCopy, null, tint = Color(t.secondary))
                    }
                    if (!l.builtIn) {
                        IconButton(onClick = { nav.go(Screen.LangEdit(l.code)) }) { Icon(Ic.Edit, null, tint = Color(t.secondary)) }
                        IconButton(onClick = { lm.delete(l.code) }) { Icon(Ic.Delete, null, tint = Color(t.secondary)) }
                    }
                }
            }
            item {
                Button(onClick = { creating = true }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("+ " + s["new_language"]) }
            }
        }
    }

    if (creating) {
        var code by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var base by remember { mutableStateOf(lm.current.code) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { creating = false },
            title = { Text(s["new_language"]) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(code, { code = it.trim().take(12) }, label = { Text(s["lang_code"]) }, singleLine = true)
                    OutlinedTextField(name, { name = it.take(30) }, label = { Text(s["lang_name"]) }, singleLine = true)
                    Text(s["based_on"], fontWeight = FontWeight.SemiBold)
                    lm.langs.forEach { l ->
                        Row(Modifier.clickable { base = l.code }, verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = base == l.code, onClick = { base = l.code }); Text(l.name)
                        }
                    }
                    err?.let { Text(it, color = Color(0xFFE53935)) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        !Regex("[A-Za-z0-9_-]{2,12}").matches(code) -> err = s["lang_code_invalid"]
                        lm.find(code) != null -> err = s["lang_exists"]
                        else -> {
                            val src = lm.find(base)?.strings ?: BaseStrings.ru
                            lm.save(Lang(code, name.ifBlank { code }, LinkedHashMap(src)))
                            creating = false
                            nav.go(Screen.LangEdit(code))
                        }
                    }
                }) { Text(s["create"]) }
            },
            dismissButton = { TextButton(onClick = { creating = false }) { Text(s["cancel"]) } }
        )
    }
}

@Composable
fun LangEditScreen(nav: Nav, code: String) {
    val lm = IllusionApp.instance.langs
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val orig = lm.find(code)
    if (orig == null || orig.builtIn) { LaunchedEffect(Unit) { nav.back() }; return }
    val edits = remember { mutableStateMapOf<String, String>().apply { BaseStrings.ru.keys.forEach { k -> put(k, orig.strings[k] ?: BaseStrings.ru[k] ?: "") } } }
    var name by remember { mutableStateOf(orig.name) }
    var filter by remember { mutableStateOf("") }
    val filterSnapshot = remember(filter) { edits.toMap() }
    val keys = remember(filter, filterSnapshot) {
        BaseStrings.ru.keys.filter {
            filter.isBlank() || it.contains(filter, true) || (filterSnapshot[it] ?: "").contains(filter, true) || (BaseStrings.ru[it] ?: "").contains(filter, true)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["edit_language"], subtitle = code, onBack = { nav.back() }, actions = {
            IconButton(onClick = { lm.save(orig.copy(name = name, strings = LinkedHashMap(edits))); nav.back() }) {
                Icon(Ic.Check, null, tint = Color.White)
            }
        })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            item {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text(s["lang_name"]) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(filter, { filter = it }, label = { Text(s["filter"]) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            }
            items(keys, key = { it }) { k ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text(k, color = Color(t.accent), fontSize = 12.sp)
                    Text("RU: " + (BaseStrings.ru[k] ?: ""), color = Color(t.secondary), fontSize = 12.sp)
                    OutlinedTextField(edits[k] ?: "", { edits[k] = it }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
