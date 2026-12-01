package com.illusion.messenger.ui


import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

import androidx.compose.foundation.layout.size
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.ui.icons.Ic
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.platform.LocalContext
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
import com.illusion.messenger.theme.accentGradientEnd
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ChatListScreen(nav: Nav) {
    val store = IllusionApp.instance.store
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<ChatItem?>(null) }
    var fabMenu by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Папки чатов (Telegram-style вкладки). null = «Все».
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var chatActionFor by remember { mutableStateOf<ChatItem?>(null) }
    var folderPickFor by remember { mutableStateOf<ChatItem?>(null) }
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
                    titleContent = {
                        // modifier = fillMaxWidth(), чтобы световой блик "пробегал" от самого угла шапки
                        // до её правого края, а не только до конца букв самого названия.
                        IllusionAppear(
                            (seasonal?.theme?.icon?.let { "$it " } ?: "") + s["app_name"],
                            modifier = Modifier.fillMaxWidth(),
                            idleAnim = IllusionApp.instance.themes.titleIdleAnim
                        )
                    },
                    searchActive = searching,
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    onSearchClose = { searching = false; query = "" },
                    searchPlaceholder = s["search"],
                    actions = {
                        IconButton(onClick = { searching = true }) {
                            Icon(Ic.Search, null, tint = Color.White)
                        }
                        // Управление папками теперь доступно только из меню настроек (SettingsScreens.kt) —
                        // пункт "Папки чатов" убран отсюда, поэтому отдельное меню (⋮) на главном экране не нужно.
                    }
                )
            }
            LaunchedEffect(store.foldersEnabled, store.folders.size, selectedFolder) {
                if (!store.foldersEnabled || (selectedFolder != null && store.folders.none { it.id == selectedFolder })) {
                    selectedFolder = null
                }
            }
            // «Хлам» — папка «себе» для пересланных файлов и текстов. Закреплена сверху, как «Сохранённое» в Telegram.
            if (store.favoritesPinned && (query.isBlank() || s["trash_tab"].contains(query, ignoreCase = true))) {
                val lastTrash = store.trash.firstOrNull()
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(t.accent).copy(alpha = 0.08f))
                        .clickable { nav.go(Screen.Trash) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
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
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    thickness = 0.5.dp,
                    color = Color(t.text).copy(alpha = 0.08f)
                )
            }
            if (chats.isEmpty() && foundMessages.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(32.dp)
                    ) {
                        Icon(
                            Ic.ChatBubbleOutline,
                            null,
                            tint = Color(t.accent).copy(alpha = 0.7f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            if (query.isBlank()) s["no_chats"] else "—",
                            color = Color(t.secondary),
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center
                        )
                        if (query.isBlank()) {
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = { nav.go(Screen.NewChat) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(t.accent))
                            ) {
                                Icon(Ic.Add, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s["new_chat"])
                            }
                        }
                    }
                }
            } else LazyColumn(Modifier.fillMaxSize()) {
                items(chats.distinctBy { it.first.id }, key = { it.first.id }) { (p, last) ->
                    val unread = store.unread[p.id] ?: 0
                    val isTyping = (store.typing[p.id] ?: 0L) > now - 5000
                    val muted = Notifier.isMuted(p.id) && now > 0
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            when (value) {
                                SwipeToDismissBoxValue.StartToEnd -> {
                                    if (Notifier.isMuted(p.id)) Notifier.unmute(ctx, p.id)
                                    else Notifier.mute(ctx, p.id, null)
                                    now = System.currentTimeMillis()
                                    false
                                }
                                SwipeToDismissBoxValue.EndToStart -> {
                                    toDelete = p
                                    false
                                }
                                else -> false
                            }
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        backgroundContent = {
                            val dir = dismissState.dismissDirection
                            val bg = when (dir) {
                                SwipeToDismissBoxValue.StartToEnd -> Color(t.accent)
                                SwipeToDismissBoxValue.EndToStart -> Color(0xFFE53935)
                                else -> Color.Transparent
                            }
                            val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                            val icon = when (dir) {
                                SwipeToDismissBoxValue.StartToEnd -> if (muted) Ic.Notifications else Ic.NotificationsOff
                                SwipeToDismissBoxValue.EndToStart -> Ic.Delete
                                else -> null
                            }
                            // Иконка увеличивается по мере свайпа (резинка), с небольшим "перехлёстом"
                            // у самого порога подтверждения — вместо статичного размера.
                            val iconScale = 0.55f + 0.7f * dismissState.progress.coerceIn(0f, 1f)
                            Box(
                                Modifier.fillMaxSize().background(bg).padding(horizontal = 20.dp),
                                contentAlignment = align
                            ) {
                                if (icon != null) Icon(icon, null, tint = Color.White,
                                    modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                            }
                        }
                    ) {
                        Row(
                            Modifier.fillMaxWidth()
                                .background(Color(t.background))
                                .roundedRow()
                                .combinedClickable(onClick = { nav.go(Screen.Chat(p.id)) }, onLongClick = { chatActionFor = p })
                                .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(p.name, p.id, 54.dp, p.online)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                        Text((if (p.isGroup) "👥 " else "") + p.name + if (p.verified) " ✔" else "", fontWeight = FontWeight.SemiBold, fontSize = 16.sp,
                                            color = Color(t.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                        NameBadge(p.id, 20.dp)
                                    }
                                    Spacer(Modifier.width(6.dp))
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
                                        // Для не-замьюченного чата счётчик рисуется градиентом (акцент → производный оттенок),
                                        // для замьюченного — остаётся плоским серым, чтобы не привлекать внимание.
                                        Modifier.clip(CircleShape)
                                            .background(if (muted) Brush.linearGradient(listOf(Color(t.secondary), Color(t.secondary))) else Brush.linearGradient(listOf(Color(t.accent), Color(t.accentGradientEnd()))))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        // Число непрочитанных плавно "прокручивается" при изменении, а не меняется мгновенно.
                                        AnimatedContent(
                                            targetState = unread,
                                            transitionSpec = {
                                                (slideInVertically { h -> if (targetState > initialState) h else -h } + androidx.compose.animation.fadeIn()) togetherWith
                                                    (slideOutVertically { h -> if (targetState > initialState) -h else h } + androidx.compose.animation.fadeOut())
                                            }, label = "unreadCount"
                                        ) { n -> Text("$n", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 78.dp, end = 12.dp),
                        thickness = 0.5.dp,
                        color = Color(t.text).copy(alpha = 0.08f)
                    )
                }
                if (foundMessages.isNotEmpty()) {
                    item { SectionHeader(s["messages_found"]) }
                    items(foundMessages.distinctBy { it.id }, key = { "m_" + it.id }) { m ->
                        val chatTitle = store.chatName(m.peerId)
                        Row(
                            Modifier.roundedRow().clickable { nav.go(Screen.Chat(m.peerId)) }.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Avatar(chatTitle, m.peerId, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(chatTitle, fontWeight = FontWeight.SemiBold, color = Color(t.text), maxLines = 1)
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
                    if (store.foldersEnabled) TextButton(onClick = { chatActionFor = null; folderPickFor = p }) { Text(s["add_to_folder"]) }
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
}

/**
 * Диалог управления папками чатов (Telegram-style): включение/выключение всей функции,
 * выбор активной папки (если вызван с onSelectFolder — из списка чатов), переименование,
 * удаление, создание новой. Используется и из меню (⋮) списка чатов, и из меню настроек —
 * из настроек передаём onSelectFolder = null, т.к. там нет списка чатов для фильтрации.
 */
@Composable
fun FolderManagementDialog(
    selectedFolder: String?,
    onSelectFolder: ((String?) -> Unit)?,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val store = IllusionApp.instance.store
    var newFolderName by remember { mutableStateOf("") }
    var renameFolder by remember { mutableStateOf<ChatFolder?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["chat_folders"]) },
        text = {
            Column {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s["folders_enabled"], color = Color(t.text), modifier = Modifier.weight(1f))
                    Switch(checked = store.foldersEnabled, onCheckedChange = { store.updateFoldersEnabled(it) })
                }
                if (store.foldersEnabled) {
                    HorizontalDivider()
                    if (onSelectFolder != null) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onSelectFolder(null); onDismiss() },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(s["folders_all"], color = if (selectedFolder == null) Color(t.accent) else Color(t.text),
                                fontWeight = if (selectedFolder == null) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                            if (selectedFolder == null) Icon(Ic.Check, null, tint = Color(t.accent), modifier = Modifier.size(18.dp))
                        }
                    }
                    store.folders.forEach { f ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .let { base -> if (onSelectFolder != null) base.clickable { onSelectFolder(f.id); onDismiss() } else base },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(f.icon + " " + f.name, color = if (selectedFolder == f.id) Color(t.accent) else Color(t.text),
                                fontWeight = if (selectedFolder == f.id) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                            IconButton(onClick = { renameFolder = f; renameText = f.name }) { Icon(Ic.Edit, null, tint = Color(t.secondary)) }
                            IconButton(onClick = { store.deleteFolder(f.id); if (selectedFolder == f.id) onSelectFolder?.invoke(null) }) {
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
                } else {
                    Text(s["folders_disabled_hint"], color = Color(t.secondary), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["close"]) } }
    )

    // Переименование одной папки (открывается через карандаш в списке управления).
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
