package com.illusion.messenger.ui

import androidx.compose.foundation.layout.size
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.ui.icons.Ic
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.ChatMessage
import com.illusion.messenger.data.ChatFolder
import com.illusion.messenger.data.MsgStatus
import com.illusion.messenger.data.TRASH_ID
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.i18n.Strings
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.delay

data class ChatItem(val id: String, val name: String, val isGroup: Boolean, val verified: Boolean,
                    val disappearSec: Int, val online: Boolean)

fun previewOf(m: ChatMessage?, s: Strings): String {
    if (m == null) return ""
    val app = IllusionApp.instance
    val body = app.node.preview(m, s)
    if (m.kind == com.illusion.messenger.data.MsgKind.CALL) return body
    return when {
        m.outgoing -> s["you"] + ": " + body
        m.sender != null -> (app.store.peer(m.sender)?.name ?: "?") + ": " + body
        else -> body
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListScreen(nav: Nav) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<ChatItem?>(null) }
    var fabMenu by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Папки чатов (Telegram-style вкладки). null = «Все».
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var chatActionFor by remember { mutableStateOf<ChatItem?>(null) }
    var folderPickFor by remember { mutableStateOf<ChatItem?>(null) }
    var manageFolders by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameFolder by remember { mutableStateOf<ChatFolder?>(null) }
    var renameText by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }

    val peerItems = store.peers
        .filter { p -> p.contact || store.messages.any { it.peerId == p.id } }
        .map { p -> ChatItem(p.id, p.name, false, p.verified, p.disappearSec, store.online[p.id] == true) }
    val groupItems = store.groups.map { g -> ChatItem(g.id, g.name, true, false, g.disappearSec, false) }
    val chats = (peerItems + groupItems)
        .map { c -> c to store.messages.lastOrNull { it.peerId == c.id } }
        .filter { query.isBlank() || it.first.name.contains(query, ignoreCase = true) }
        .filter { selectedFolder == null || store.folders.firstOrNull { f -> f.id == selectedFolder }?.chatIds?.contains(it.first.id) == true }
        .sortedByDescending { it.second?.ts ?: 0L }
    val foundMessages = if (query.length < 2) emptyList() else store.messages
        .filter { it.text.contains(query, true) || (it.fileName?.contains(query, true) == true) }
        .sortedByDescending { it.ts }.take(50)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            val seasonal = IllusionApp.instance.themes.activeSeasonalConfig()
            // Анимация частиц сезонной темы больше не рисуется узкой полосой тут — теперь это
            // один общий слой на весь экран в MainActivity, поверх всего приложения.
            Box {
                TgTopBar(
                    title = s["app_name"],
                    titleContent = if (!searching) ({
                        // modifier = fillMaxWidth(), чтобы световой блик "пробегал" от самого угла шапки
                        // до её правого края, а не только до конца букв самого названия.
                        IllusionAppear((seasonal?.theme?.icon?.let { "$it " } ?: "") + s["app_name"], modifier = Modifier.fillMaxWidth())
                    }) else null,
                    actions = {
                        IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                            Icon(if (searching) Ic.Close else Ic.Search, null, tint = Color.White)
                        }
                    }
                )
            }
            if (searching) OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text(s["search"]) },
                modifier = Modifier.fillMaxWidth().padding(8.dp)
            )
            // Вкладки папок (как в Telegram): «Все» + пользовательские папки + кнопка управления.
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FolderChip(s["folders_all"], selectedFolder == null, t, onClick = { selectedFolder = null })
                    }
                    items(store.folders, key = { it.id }) { f ->
                        FolderChip(f.icon + " " + f.name, selectedFolder == f.id, t,
                            onClick = { selectedFolder = f.id },
                            onLongClick = { renameFolder = f; renameText = f.name })
                    }
                }
                IconButton(onClick = { manageFolders = true }) { Icon(Ic.Add, null, tint = Color(t.secondary)) }
            }
            // «Хлам» — папка «себе» для пересланных файлов и текстов. Закреплена сверху, как «Сохранённое» в Telegram.
            if (query.isBlank() || s["trash_tab"].contains(query, ignoreCase = true)) {
                val lastTrash = store.trash.firstOrNull()
                Row(
                    Modifier.roundedRow().clickable { nav.go(Screen.Trash) }.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(54.dp).clip(CircleShape).background(Color(t.accent)), contentAlignment = Alignment.Center) {
                        Icon(Ic.Delete, null, tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s["trash_tab"], fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color(t.text))
                        Text(
                            if (lastTrash == null) s["trash_empty_short"] else IllusionApp.instance.node.preview(
                                ChatMessage(lastTrash.id, TRASH_ID, true, lastTrash.kind, lastTrash.text, lastTrash.file, lastTrash.ts, MsgStatus.SENT, lastTrash.fileName), s
                            ),
                            color = Color(t.secondary), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (lastTrash != null) Text(formatTime(lastTrash.ts), color = Color(t.secondary), fontSize = 13.sp)
                }
            }
            if (chats.isEmpty() && foundMessages.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (query.isBlank()) s["no_chats"] else "—", color = Color(t.secondary), textAlign = TextAlign.Center)
                }
            } else LazyColumn(Modifier.fillMaxSize()) {
                items(chats, key = { it.first.id }) { (p, last) ->
                    val unread = store.unread[p.id] ?: 0
                    val isTyping = (store.typing[p.id] ?: 0L) > now - 5000
                    Row(
                        Modifier.roundedRow()
                            .combinedClickable(onClick = { nav.go(Screen.Chat(p.id)) }, onLongClick = { chatActionFor = p })
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(p.name, p.id, 54.dp, p.online)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text((if (p.isGroup) "👥 " else "") + p.name + if (p.verified) " ✔" else "", fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                                    color = Color(t.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                NameBadge(p.id, 15.dp)
                                val muted = Notifier.isMuted(p.id) && now > 0
                                if (muted) Icon(Ic.NotificationsOff, null, tint = Color(t.secondary), modifier = Modifier.padding(end = 4.dp).size(15.dp))
                                if (p.disappearSec > 0) Text("⏱ ", fontSize = 12.sp)
                                if (last != null) Text(formatTime(last.ts), color = Color(t.secondary), fontSize = 13.sp)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isTyping) ActivityLine(p.id, p.isGroup, s, Color(t.accent), 15.sp, Modifier.weight(1f))
                                else Text(
                                    if (store.keyWarnings.containsKey(p.id)) "⚠️" else previewOf(last, s),
                                    color = Color(t.secondary), fontSize = 15.sp,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                                )
                                if (unread > 0) Box(
                                    // Чат без звука — серый счётчик, как в Telegram
                                    Modifier.clip(CircleShape).background(Color(if (Notifier.isMuted(p.id)) t.secondary else t.accent)).padding(horizontal = 7.dp, vertical = 2.dp)
                                ) { Text("$unread", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
                if (foundMessages.isNotEmpty()) {
                    item { SectionHeader(s["messages_found"]) }
                    items(foundMessages, key = { "m_" + it.id }) { m ->
                        val p = store.peer(m.peerId)
                        Row(
                            Modifier.roundedRow().clickable { nav.go(Screen.Chat(m.peerId)) }.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(p?.name ?: "?", m.peerId, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p?.name ?: "?", fontWeight = FontWeight.SemiBold, color = Color(t.text), maxLines = 1)
                                Text(previewOf(m, s), color = Color(t.secondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Text(formatTime(m.ts), color = Color(t.secondary), fontSize = 12.sp)
                        }
                    }
                }
                item { Spacer(Modifier.height(LocalBottomInset.current)) }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = (18.dp + LocalBottomInset.current - 24.dp).coerceAtLeast(18.dp))) {
            // Стеклянная кнопка. Размытие фона здесь не включаем: кнопка сама внутри размываемого экрана
            GlassFab(null, Ic.Edit) { fabMenu = true }
            DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                DropdownMenuItem(text = { Text(s["new_chat"]) }, leadingIcon = { Icon(Ic.Person, null) },
                    onClick = { fabMenu = false; nav.go(Screen.NewChat) })
                DropdownMenuItem(text = { Text(s["new_group"]) }, leadingIcon = { Icon(Ic.Group, null) },
                    onClick = { fabMenu = false; nav.go(Screen.NewGroup) })
            }
        }
    }

    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(if (p.isGroup) s["leave_delete_group"] else s["delete_chat"]) },
            text = { Text(p.name) },
            confirmButton = { TextButton(onClick = {
                if (p.isGroup) {
                    if (store.group(p.id)?.left == false) IllusionApp.instance.node.leaveGroup(p.id)
                    store.removeGroup(p.id)
                } else store.removePeer(p.id)
                toDelete = null
            }) { Text(s["delete"], color = Color(0xFFE53935)) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(s["cancel"]) } }
        )
    }

    // Меню долгого нажатия на чат: добавить в папку или удалить чат.
    chatActionFor?.let { p ->
        AlertDialog(
            onDismissRequest = { chatActionFor = null },
            title = { Text(p.name) },
            text = {
                Column {
                    TextButton(onClick = { chatActionFor = null; folderPickFor = p }) { Text(s["add_to_folder"]) }
                    TextButton(onClick = { val target = p; chatActionFor = null; toDelete = target }) {
                        Text(if (p.isGroup) s["leave_delete_group"] else s["delete_chat"], color = Color(0xFFE53935))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { chatActionFor = null }) { Text(s["cancel"]) } }
        )
    }

    // Отметить/снять чат в одной или нескольких папках.
    folderPickFor?.let { p ->
        AlertDialog(
            onDismissRequest = { folderPickFor = null },
            title = { Text(s["add_to_folder"]) },
            text = {
                Column {
                    if (store.folders.isEmpty()) Text(s["no_folders_yet"], color = Color(t.secondary))
                    store.folders.forEach { f ->
                        val checked = f.chatIds.contains(p.id)
                        Row(
                            Modifier.fillMaxWidth().clickable { store.setChatInFolder(f.id, p.id, !checked) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { on -> store.setChatInFolder(f.id, p.id, on) })
                            Text(f.icon + " " + f.name, color = Color(t.text))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { folderPickFor = null }) { Text(s["close"]) } }
        )
    }

    // Управление папками: переименование, удаление, создание новой.
    if (manageFolders) AlertDialog(
        onDismissRequest = { manageFolders = false },
        title = { Text(s["chat_folders"]) },
        text = {
            Column {
                store.folders.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(f.icon + " " + f.name, color = Color(t.text), modifier = Modifier.weight(1f))
                        IconButton(onClick = { renameFolder = f; renameText = f.name }) { Icon(Ic.Edit, null, tint = Color(t.secondary)) }
                        IconButton(onClick = { store.deleteFolder(f.id); if (selectedFolder == f.id) selectedFolder = null }) {
                            Icon(Ic.Delete, null, tint = Color(0xFFE53935))
                        }
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, singleLine = true,
                        placeholder = { Text(s["new_folder_name"]) }, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        if (newFolderName.isNotBlank()) { store.addFolder(newFolderName.trim()); newFolderName = "" }
                    }) { Icon(Ic.Add, null, tint = Color(t.accent)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { manageFolders = false }) { Text(s["close"]) } }
    )

    // Переименование одной папки (открывается долгим нажатием на вкладку или через список управления).
    renameFolder?.let { f ->
        AlertDialog(
            onDismissRequest = { renameFolder = null },
            title = { Text(s["rename_folder"]) },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = {
                if (renameText.isNotBlank()) store.renameFolder(f.id, renameText.trim()); renameFolder = null
            }) { Text(s["save"]) } },
            dismissButton = { TextButton(onClick = { renameFolder = null }) { Text(s["cancel"]) } }
        )
    }
}

/** Одна вкладка-чип в полосе папок чатов. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(label: String, selected: Boolean, t: com.illusion.messenger.theme.IllusionTheme, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Box(
        Modifier.clip(RoundedCornerShape(16.dp))
            .background(if (selected) Color(t.accent) else Color(t.secondary).copy(alpha = 0.14f))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick ?: {})
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(label, color = if (selected) Color.White else Color(t.text), fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}
