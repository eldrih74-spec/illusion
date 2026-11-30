package com.illusion.messenger.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.Images
import com.illusion.messenger.theme.IllusionTheme
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.ui.icons.Ic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «Оформление чата»: своя тема и свои обои только для этого собеседника или группы. */
@Composable
fun ChatLookScreen(nav: Nav, chatId: String) {
    val app = IllusionApp.instance
    val themes = app.themes
    val store = app.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val name = store.group(chatId)?.name ?: store.peer(chatId)?.name ?: "?"
    val look = themes.look(chatId)
    val chatTheme = themes.themeFor(chatId)
    val wp = themes.wallpaperFor(chatId)

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val b = withContext(Dispatchers.IO) { Images.compressPhoto(ctx, uri, 1920) }
            if (b != null) themes.setChatWallpaper(chatId, b) else toast(ctx, s["photo_failed"])
        }
    }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["chat_look"], subtitle = name, onBack = { nav.back() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Живое превью: так будет выглядеть именно этот чат
            Box(Modifier.padding(16.dp)) { ChatLookPreview(chatTheme, wp, themes.dimFor(chatId), name) }

            SectionHeader(s["chat_look_theme"])
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    ThemeChip(themes.current, s["as_app"], look.themeId == null) { themes.setChatTheme(chatId, null) }
                }
                items(themes.themes.distinctBy { it.id }, key = { it.id }) { th ->
                    ThemeChip(th, th.name, look.themeId == th.id) { themes.setChatTheme(chatId, th.id) }
                }
            }

            SectionHeader(s["chat_wallpaper"])
            SettingsItem(Ic.Photo, s["wp_choose"], if (look.wallpaper != null) "✓" else null) {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            SettingsItem(Ic.Wallpaper, s["wp_as_app"], if (look.wallpaper == null && !look.noWallpaper) "✓" else null) {
                themes.clearChatWallpaper(chatId, none = false)
            }
            SettingsItem(Ic.Close, s["wp_none"], if (look.noWallpaper) "✓" else null) {
                themes.clearChatWallpaper(chatId, none = true)
            }
            if (look.wallpaper != null) {
                Text(s["wp_dim"], color = Color(t.secondary), fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, top = 8.dp))
                Slider(value = look.dim, onValueChange = { themes.setChatDim(chatId, it) }, valueRange = 0f..0.7f,
                    modifier = Modifier.padding(horizontal = 16.dp))
            }

            if (!look.isDefault) {
                Spacer(Modifier.height(8.dp))
                SettingsItem(Ic.Restore, s["chat_look_reset"]) { themes.resetChat(chatId) }
            }
            Text(s["chat_look_hint"], color = Color(t.secondary), fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Карточка темы: мини-чат в её цветах. */
@Composable
private fun ThemeChip(th: IllusionTheme, label: String, selected: Boolean, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(92.dp)) {
        Column(
            Modifier.size(92.dp, 120.dp).clip(RoundedCornerShape(18.dp))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) Color(t.accent) else Color(t.secondary).copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                .background(Color(th.chatBg)).clickable(onClick = onClick)
        ) {
            Box(Modifier.fillMaxWidth().height(22.dp).background(Color(th.primary)), contentAlignment = Alignment.Center) {
                if (th.icon != null) Text(th.icon, fontSize = 12.sp)
            }
            Column(Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(46.dp, 14.dp).clip(RoundedCornerShape(7.dp)).background(Color(th.bubbleIn)))
                Box(Modifier.align(Alignment.End).size(52.dp, 14.dp).clip(RoundedCornerShape(7.dp)).background(Color(th.bubbleOut)))
                Box(Modifier.size(36.dp, 14.dp).clip(RoundedCornerShape(7.dp)).background(Color(th.bubbleIn)))
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.End) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(Color(th.accent)))
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(label, color = Color(if (selected) t.accent else t.text), fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Превью чата в выбранной теме и с выбранными обоями. */
@Composable
private fun ChatLookPreview(th: IllusionTheme, wallpaper: java.io.File?, dim: Float, name: String) {
    Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(22.dp)).background(Color(th.chatBg))) {
        if (wallpaper != null) {
            val img = remember(wallpaper.absolutePath) { Images.load(wallpaper, 1080) }
            if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(Color(th.primary)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)))
                Spacer(Modifier.width(10.dp))
                Text(name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Column(Modifier.fillMaxWidth().weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
                Box(Modifier.clip(RoundedCornerShape(16.dp, 16.dp, 16.dp, 4.dp)).background(Color(th.bubbleIn)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("Привет! Как тебе новая тема?", color = Color(th.text), fontSize = 14.sp)
                }
                Box(Modifier.align(Alignment.End).clip(RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp)).background(Color(th.bubbleOut)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text("Только для нашего чата  ✓✓", color = Color(th.text), fontSize = 14.sp)
                }
            }
            Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(Color(th.background)).padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Сообщение", color = Color(th.secondary), fontSize = 14.sp, modifier = Modifier.weight(1f))
                Box(Modifier.size(22.dp).clip(CircleShape).background(Color(th.accent)))
            }
        }
    }
}
