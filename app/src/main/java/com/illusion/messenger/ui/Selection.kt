package com.illusion.messenger.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.TRASH_ID
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.ui.icons.Ic

/** Кружок-отметка слева от сообщения в режиме выделения (как в Telegram). */
@Composable
fun SelectCheck(visible: Boolean, checked: Boolean) {
    val t = LocalAppTheme.current
    AnimatedVisibility(visible, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
        val k by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.5f), label = "chk")
        Box(Modifier.padding(start = 6.dp, end = 4.dp).size(24.dp).clip(CircleShape)
            .background(if (checked) Color(t.accent) else Color.White.copy(alpha = 0.35f))
            .border(1.8.dp, if (checked) Color(t.accent) else Color.White, CircleShape),
            contentAlignment = Alignment.Center) {
            if (checked) Icon(Ic.Check, null, tint = Color.White, modifier = Modifier.size(15.dp).graphicsLayer { scaleX = k; scaleY = k })
        }
    }
}

/** Шапка в режиме выделения: ✕, «Выбрано: N», быстрые действия. */
@Composable
fun SelectionTopBar(count: Int, canReply: Boolean, canCopy: Boolean, glass: GlassState? = null, glassLook: Boolean = glass != null, onClose: () -> Unit, onReply: () -> Unit, onCopy: () -> Unit) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    val fg = if (glassLook) Color(t.text) else Color.White
    val rowContent: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Ic.Close, null, tint = fg) }
            Text(s["selected_n"] + ": " + count, color = fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (canReply) IconButton(onClick = onReply) { Icon(Ic.Reply, s["reply"], tint = fg) }
            if (canCopy) IconButton(onClick = onCopy) { Icon(Ic.ContentCopy, s["copy"], tint = fg) }
        }
    }
    if (glassLook) {
        val alpha = if (glass == null) (if (t.dark) 0.72f else 0.78f) else null
        GlassSurface(glass, RoundedCornerShape(24.dp), Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), blur = 24.dp, tintAlpha = alpha) {
            rowContent()
        }
    } else {
        Surface(color = Color(t.primary), shape = RectangleShape, shadowElevation = 0.dp) {
            rowContent()
        }
    }
}

/** Низ экрана в режиме выделения: две большие стеклянные кнопки «Удалить» и «Переслать». */
@Composable
fun SelectionBottomBar(canForward: Boolean, glass: GlassState? = null, onDelete: () -> Unit, onForward: () -> Unit) {
    val t = LocalAppTheme.current
    val s = LocalStrings.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigAction(Ic.Delete, s["delete"], MenuColors.Delete, glass, Modifier.weight(1f), onDelete)
        if (canForward) BigAction(Ic.Forward, s["forward"], Color(t.accent), glass, Modifier.weight(1f), onForward)
    }
}

@Composable
private fun BigAction(icon: ImageVector, label: String, tint: Color, glass: GlassState?, modifier: Modifier, onClick: () -> Unit) {
    val t = LocalAppTheme.current
    val alpha = if (glass == null) (if (t.dark) 0.72f else 0.78f) else null
    GlassSurface(glass, RoundedCornerShape(26.dp), modifier = modifier, blur = 22.dp, tintAlpha = alpha) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 13.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Удалить несколько: «у себя» всегда, «у всех» — если это можно для каждого из выбранных. */
@Composable
fun DeleteManyDialog(count: Int, canForAll: Boolean, isGroup: Boolean, onDismiss: () -> Unit, onDelete: (forAll: Boolean) -> Unit) {
    val s = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["delete_n_title"] + " $count?") },
        text = {
            Column {
                SettingsItem(Ic.Delete, s["delete_for_me"], s["delete_me_hint"]) { onDismiss(); onDelete(false) }
                if (canForAll) SettingsItem(Ic.Delete, s["delete_for_all"], if (isGroup) s["delete_all_hint_group"] else s["delete_all_hint"]) {
                    onDismiss(); onDelete(true)
                }
                if (!canForAll) Text(s["delete_all_unavailable"], color = Color(LocalAppTheme.current.secondary), fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["cancel"]) } }
    )
}

/** Выбор чатов для пересылки: поиск, отметки, «Отправить». Один выбранный чат — после отправки он откроется. */
@Composable
fun ForwardDialog(count: Int, allowTrash: Boolean = true, onDismiss: () -> Unit, onSend: (List<String>) -> Unit) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var query by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<String>() }
    val lastTs = store.messages.groupBy { it.peerId }.mapValues { (_, v) -> v.maxOf { it.ts } }
    val chats = (store.groups.filter { !it.left }.map { Triple(it.id, it.name, true) } +
        store.peers.filter { p -> p.contact || lastTs.containsKey(p.id) }.map { Triple(it.id, it.name, false) })
        .filter { query.isBlank() || it.second.contains(query, ignoreCase = true) }
        .sortedByDescending { lastTs[it.first] ?: 0L }
    // «Хлам» — локальная папка «себе», всегда сверху, если подходит под поиск
    val showTrash = allowTrash && (query.isBlank() || s["trash_tab"].contains(query, ignoreCase = true))

    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(t.background)).padding(vertical = 14.dp)) {
            Text(s["forward_to"] + if (count > 1) " ($count)" else "", color = Color(t.text), fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp))
            Text(s["fwd_hint"], color = Color(t.secondary), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp))
            OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text(s["search"]) },
                leadingIcon = { Icon(Ic.Search, null) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                if (showTrash) item {
                    val on = TRASH_ID in chosen
                    Row(Modifier.roundedRow().clickable { if (on) chosen.remove(TRASH_ID) else chosen.add(TRASH_ID) }.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(Color(t.accent)), contentAlignment = Alignment.Center) {
                            Icon(Ic.Delete, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(s["trash_tab"], color = Color(t.text), fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) Color(t.accent) else Color.Transparent)
                            .border(1.8.dp, if (on) Color(t.accent) else Color(t.secondary), CircleShape), contentAlignment = Alignment.Center) {
                            if (on) Icon(Ic.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                }
                items(chats.distinctBy { it.first }, key = { it.first }) { (id, name, isGroup) ->
                    val on = id in chosen
                    Row(Modifier.roundedRow().clickable { if (on) chosen.remove(id) else chosen.add(id) }.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Avatar(name, id, 42.dp, !isGroup && store.online[id] == true)
                        Spacer(Modifier.width(12.dp))
                        Text((if (isGroup) "👥 " else "") + name, color = Color(t.text), fontWeight = FontWeight.Medium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) Color(t.accent) else Color.Transparent)
                            .border(1.8.dp, if (on) Color(t.accent) else Color(t.secondary), CircleShape), contentAlignment = Alignment.Center) {
                            if (on) Icon(Ic.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                }
                if (chats.isEmpty() && !showTrash) item { Text("—", color = Color(t.secondary), modifier = Modifier.padding(20.dp)) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(s["cancel"]) }
                Spacer(Modifier.width(6.dp))
                Button(onClick = { onSend(chosen.toList()) }, enabled = chosen.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(t.accent)), shape = RoundedCornerShape(20.dp)) {
                    Icon(Ic.Forward, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (chosen.size > 1) s["forward_send"] + " (" + chosen.size + ")" else s["forward_send"])
                }
            }
        }
    }
}
