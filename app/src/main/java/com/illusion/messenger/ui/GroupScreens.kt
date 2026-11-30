package com.illusion.messenger.ui

import com.illusion.messenger.ui.icons.Ic
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.Peer
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.theme.LocalAppTheme

/** Список собеседников с галочками. */
@Composable
private fun PeerChecklist(peers: List<Peer>, selected: MutableList<String>) {
    val store = IllusionApp.instance.store
    val t = LocalAppTheme.current
    peers.forEach { p ->
        val checked = p.id in selected
        Row(
            Modifier.fillMaxWidth().clickable { if (checked) selected.remove(p.id) else selected.add(p.id) }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = checked, onCheckedChange = { if (it) selected.add(p.id) else selected.remove(p.id) })
            Avatar(p.name, p.id, 40.dp, store.online[p.id] == true)
            Spacer(Modifier.width(12.dp))
            Text(p.name, color = Color(t.text))
        }
    }
}

@Composable
fun NewGroupScreen(nav: Nav) {
    val app = IllusionApp.instance
    val store = app.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    val contacts = store.peers.filter { it.contact || store.messages.any { m -> m.peerId == it.id } }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["new_group"], subtitle = s["members_count"] + ": " + (selected.size + 1), onBack = { nav.back() }, actions = {
            IconButton(onClick = {
                when {
                    name.isBlank() -> toast(ctx, s["group_name"])
                    selected.isEmpty() -> toast(ctx, s["pick_members"])
                    else -> nav.replace(Screen.Chat(app.node.createGroup(name.trim(), selected.toList())))
                }
            }) { Icon(Ic.Check, null, tint = Color.White) }
        })
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(s["group_name"]) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(16.dp))
                SectionHeader(s["pick_members"])
                if (contacts.isEmpty()) Text(s["no_chats"], color = Color(t.secondary), modifier = Modifier.padding(16.dp))
            }
            item { PeerChecklist(contacts, selected) }
            item {
                Text(s["group_hint"], color = Color(t.secondary), fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
fun GroupInfoScreen(nav: Nav, gid: String) {
    var showMute by remember { mutableStateOf(false) }
    var showBadgePicker by remember { mutableStateOf(false) }
    var showBgPicker by remember { mutableStateOf(false) }
    val app = IllusionApp.instance
    val store = app.store
    val node = app.node
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val g = store.group(gid)
    if (g == null) { LaunchedEffect(Unit) { nav.back() }; return }
    val isOwner = g.owner == store.myId
    var name by remember(gid) { mutableStateOf(g.name) }
    LaunchedEffect(g.name) { name = g.name }
    var adding by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["group_info"], subtitle = s["members_count"] + ": " + g.members.size, onBack = { nav.back() })
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                // Шапка с цветным фоном — как в профиле собеседника: сюда и рисуется выбранный фон (значками/картинкой/видео).
                ProfileBackdrop(g.id, Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(g.name, g.id, 64.dp, fullScreenView = true)
                        NameBadge(g.id, 24.dp)
                        Spacer(Modifier.width(14.dp))
                        OutlinedTextField(name, { name = it.take(40) }, label = { Text(s["group_name"]) }, singleLine = true,
                            modifier = Modifier.weight(1f), enabled = !g.left,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                focusedLabelColor = Color.White, unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
                                focusedBorderColor = Color.White, unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
                                cursorColor = Color.White
                            ))
                        if (!g.left && name.isNotBlank() && name != g.name)
                            IconButton(onClick = { node.renameGroup(gid, name.trim()) }) { Icon(Ic.Check, null, tint = Color.White) }
                    }
                }
                if (g.left) Text(s["group_left"], color = Color(0xFFE53935), modifier = Modifier.padding(horizontal = 16.dp))
                SectionHeader(s["members"])
                MuteItem(g.id) { showMute = true }
                SettingsItem(Ic.EmojiEmotions, s["name_badge"]) { showBadgePicker = true }
                SettingsItem(Ic.Wallpaper, s["profile_bg"]) { showBgPicker = true }
                if (!g.left) SettingsItem(Ic.PersonAdd, s["add_members"]) { adding = true }
            }
            items(g.members.distinct(), key = { it }) { id ->
                val me = id == store.myId
                val p = store.peer(id)
                val pname = if (me) store.myName + " (" + s["you"] + ")" else p?.name ?: "?"
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !me) { nav.go(Screen.UserProfile(id)) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(pname, id, 44.dp, !me && store.online[id] == true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pname, color = Color(t.text), fontWeight = FontWeight.SemiBold)
                        Text(when {
                            id == g.owner -> s["group_owner"]
                            me -> ""
                            store.online[id] == true -> s["online"]
                            else -> s["offline"]
                        }, color = Color(t.secondary), fontSize = 13.sp)
                    }
                    if (isOwner && !me && !g.left) IconButton(onClick = { node.removeMember(gid, id) }) {
                        Icon(Ic.PersonRemove, null, tint = Color(t.secondary))
                    }
                }
            }
            item {
                Spacer(Modifier.heightIn(min = 12.dp))
                if (!g.left) SettingsItem(Ic.ExitToApp, s["leave_group"]) { confirmLeave = true }
            }
        }
    }

    if (adding) {
        val selected = remember { mutableStateListOf<String>() }
        val candidates = store.peers.filter { it.id !in g.members && (it.contact || store.messages.any { m -> m.peerId == it.id }) }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(s["add_members"]) },
            text = {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    if (candidates.isEmpty()) item { Text("—") }
                    item { PeerChecklist(candidates, selected) }
                }
            },
            confirmButton = { TextButton(onClick = {
                if (selected.isNotEmpty()) node.addMembers(gid, selected.toList())
                adding = false
            }) { Text(s["ok"]) } },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(s["cancel"]) } }
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(s["leave_group"] + "?") },
            text = { Text(g.name) },
            confirmButton = { TextButton(onClick = { node.leaveGroup(gid); confirmLeave = false }) { Text(s["leave_group"], color = Color(0xFFE53935)) } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(s["cancel"]) } }
        )
    }
    if (showMute) MuteDialog(g.id, onDismiss = { showMute = false })
    if (showBadgePicker) BadgePickerDialog(g.id, onDismiss = { showBadgePicker = false })
    if (showBgPicker) ProfileBgPickerDialog(g.id, onDismiss = { showBgPicker = false })
}
