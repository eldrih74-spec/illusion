package com.illusion.messenger.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.ChatMessage
import com.illusion.messenger.data.MsgKind
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.Images
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.ui.icons.Ic

/**
 * Плашка закреплённого под шапкой чата, как в Telegram.
 * Слева — полоска-индикатор (сегменты по числу закреплённых, активный ярче), подпись «Закреплённое сообщение #2»,
 * текст и миниатюра фото. Нажатие — перейти к сообщению и переключиться на предыдущее закреплённое.
 * Справа — список всех закреплённых (если их несколько) или ✕ «Открепить».
 */
@Composable
fun PinnedBar(pinned: List<ChatMessage>, index: Int, preview: (ChatMessage) -> String,
              glass: GlassState? = null,
              glassLook: Boolean = glass != null,
              onClick: () -> Unit, onList: () -> Unit, onUnpin: () -> Unit) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val store = IllusionApp.instance.store
    if (pinned.isEmpty()) return
    val i = index.coerceIn(0, pinned.lastIndex)
    val m = pinned[i]
    val rowContent: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().height(52.dp).clickable(onClick = onClick).padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Индикатор: до 4 сегментов, как в Telegram
            val segs = pinned.size.coerceAtMost(4)
            val active = if (pinned.size <= 4) i else (i * 4 / pinned.size).coerceIn(0, 3)
            Column(Modifier.width(3.dp).fillMaxHeight().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(segs) { k ->
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(2.dp))
                        .background(Color(t.accent).copy(alpha = if (k == segs - 1 - active) 1f else 0.3f)))
                }
            }
            Spacer(Modifier.width(10.dp))
            val f = m.file?.takeIf { m.kind == MsgKind.PHOTO }?.let { store.media(it) }
            if (f != null) {
                val img = remember(m.file) { Images.load(f, 120) }
                if (img != null) { Image(img, null, Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop); Spacer(Modifier.width(8.dp)) }
            }
            AnimatedContent(targetState = m, transitionSpec = {
                (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
            }, label = "pin", modifier = Modifier.weight(1f)) { mm ->
                val num = pinned.indexOf(mm)
                Column {
                    Text(s["pinned_msg"] + if (pinned.size > 1 && num >= 0) " #${num + 1}" else "",
                        color = Color(t.accent), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(preview(mm), color = Color(t.text), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (pinned.size > 1) IconButton(onClick = onList) { Icon(Ic.Pin, s["pinned_list"], tint = Color(t.secondary)) }
            else IconButton(onClick = onUnpin) { Icon(Ic.Close, s["unpin"], tint = Color(t.secondary)) }
        }
    }
    if (glassLook) {
        val alpha = if (glass == null) (if (t.dark) 0.72f else 0.78f) else null
        GlassSurface(glass, RoundedCornerShape(18.dp), Modifier.padding(horizontal = 8.dp, vertical = 4.dp).fillMaxWidth(), blur = 20.dp, tintAlpha = alpha) {
            rowContent()
        }
    } else {
        Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp).fillMaxWidth().glassPanel(t, RoundedCornerShape(18.dp))) {
            rowContent()
        }
    }
}

/** Все закреплённые сообщения чата: перейти к любому, открепить одно или все. */
@Composable
fun PinnedListDialog(pinned: List<ChatMessage>, nameOf: (ChatMessage) -> String, preview: (ChatMessage) -> String,
                     onDismiss: () -> Unit, onJump: (ChatMessage) -> Unit, onUnpin: (ChatMessage) -> Unit, onUnpinAll: () -> Unit) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(t.background)).padding(vertical = 14.dp)) {
            Text(s["pinned_list"] + " · " + pinned.size, color = Color(t.text), fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(pinned.asReversed().distinctBy { it.id }, key = { it.id }) { m ->
                    Row(Modifier.roundedRow().clickable { onJump(m) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Color(t.accent).copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center) { Icon(Ic.Pin, null, tint = Color(t.accent), modifier = Modifier.size(18.dp)) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(nameOf(m) + " · " + formatTime(m.ts), color = Color(t.secondary), fontSize = 12.sp, maxLines = 1)
                            Text(preview(m), color = Color(t.text), fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onUnpin(m) }) { Icon(Ic.PinOff, s["unpin"], tint = Color(t.secondary)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onUnpinAll) { Text(s["unpin_all"], color = MenuColors.Delete) }
                TextButton(onClick = onDismiss) { Text(s["close"]) }
            }
        }
    }
}

/** «Открепить все?»: только у себя или у всех. */
@Composable
fun UnpinAllDialog(count: Int, isGroup: Boolean, onDismiss: () -> Unit, onUnpin: (forAll: Boolean) -> Unit) {
    val s = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["unpin_all"] + " ($count)?") },
        text = {
            Column {
                SettingsItem(Ic.PinOff, s["pin_for_all"], if (isGroup) s["pin_all_hint_group"] else s["pin_all_hint"]) { onDismiss(); onUnpin(true) }
                SettingsItem(Ic.PinOff, s["pin_for_me"], s["pin_me_hint"]) { onDismiss(); onUnpin(false) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["cancel"]) } }
    )
}
