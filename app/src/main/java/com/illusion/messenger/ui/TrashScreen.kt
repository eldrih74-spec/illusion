package com.illusion.messenger.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.MsgKind
import com.illusion.messenger.data.TrashItem
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.media.AudioPlayer
import com.illusion.messenger.ui.icons.Ic
import com.illusion.messenger.media.Images
import com.illusion.messenger.p2p.P2PNode
import com.illusion.messenger.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * «Хлам»: папка «себе» для файлов и текстов — пересланных из любого чата через обычное меню «Переслать»,
 * а также добавленных прямо с устройства кнопкой «+» (фото/видео из галереи или любой файл).
 * Хранится только на этом телефоне, никуда не отправляется.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrashScreen(nav: Nav) {
    val app = IllusionApp.instance
    val store = app.store
    val node = app.node
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var viewer by remember { mutableStateOf<Pair<File, String?>?>(null) }
    var actionsFor by remember { mutableStateOf<TrashItem?>(null) }
    var toRemove by remember { mutableStateOf<TrashItem?>(null) }
    var toForward by remember { mutableStateOf<TrashItem?>(null) }
    var addMenu by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { AudioPlayer.stop() } }

    val pickPhotoVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val mime = ctx.contentResolver.getType(uri) ?: ""
            val isVid = mime.startsWith("video/")
            val ok = withContext(Dispatchers.IO) {
                if (isVid) {
                    val bytes = Images.readLimited(ctx, uri, P2PNode.MAX_MEDIA)
                    if (bytes != null) { store.addToTrashFromDevice(MsgKind.VIDEO, bytes, "mp4", null); true } else false
                } else {
                    val bytes = Images.compressPhoto(ctx, uri)
                    if (bytes != null) { store.addToTrashFromDevice(MsgKind.PHOTO, bytes, "jpg", null); true } else false
                }
            }
            if (!ok) toast(ctx, if (isVid) s["file_too_large"] else s["photo_failed"])
        }
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val display = withContext(Dispatchers.IO) { (Images.displayName(ctx, uri) ?: "file").replace('/', '_').replace('\\', '_').take(120) }
            val bytes = withContext(Dispatchers.IO) { Images.readLimited(ctx, uri, P2PNode.MAX_MEDIA) }
            if (bytes != null) store.addToTrashFromDevice(MsgKind.FILE, bytes, display.substringAfterLast('.', "bin"), display)
            else toast(ctx, s["file_too_large"])
        }
    }

    Column(Modifier.fillMaxSize()) {
        TgTopBar(s["trash_tab"], onBack = { nav.back() }, actions = {
            Box {
                IconButton(onClick = { addMenu = true }) { Icon(Ic.Add, null, tint = Color.White) }
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(text = { Text(s["trash_photo_video"]) }, leadingIcon = { Icon(Ic.Photo, null) }, onClick = {
                        addMenu = false
                        pickPhotoVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    })
                    DropdownMenuItem(text = { Text(s["file"]) }, leadingIcon = { Icon(Ic.InsertDriveFile, null) }, onClick = {
                        addMenu = false
                        pickFile.launch("*/*")
                    })
                }
            }
        })
        if (store.trash.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                Text(s["trash_forward_hint"], color = Color(t.secondary), textAlign = TextAlign.Center)
            }
        } else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp)) {
            items(store.trash.distinctBy { it.id }, key = { it.id }) { ti ->
                val file = ti.file?.let { store.media(it) }
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp))
                        .background(Color(t.bubbleIn))
                        .combinedClickable(
                            onClick = {
                                when (ti.kind) {
                                    MsgKind.PHOTO, MsgKind.FILE, MsgKind.VIDEO, MsgKind.STICKER -> if (file != null) viewer = file to ti.fileName
                                    MsgKind.VOICE -> file?.let { AudioPlayer.toggle(it) }
                                    else -> {}
                                }
                            },
                            onLongClick = { actionsFor = ti }
                        )
                        .padding(10.dp)
                ) {
                    if (ti.sourceName != null) {
                        Text(s["forwarded_from"] + " " + ti.sourceName, color = Color(t.accent), fontSize = 12.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                    }
                    when (ti.kind) {
                        MsgKind.TEXT -> Text(ti.text, color = Color(t.text))
                        MsgKind.PHOTO -> {
                            val img by produceState<ImageBitmap?>(null, file?.absolutePath) {
                                value = withContext(Dispatchers.IO) { file?.let { Images.load(it, 720) } }
                            }
                            img?.let { Image(it, null, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) }
                        }
                        MsgKind.VIDEO -> {
                            // Видео в "Хламе" теперь тоже проигрывается беззвучно и по кругу прямо
                            // в предпросмотре, как и в чате/диалоге отправки файла.
                            Box(Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black)) {
                                if (file != null) InlineVideoPreview(file, Modifier.fillMaxSize())
                            }
                        }
                        MsgKind.FILE -> FileBubbleContent(file, ti.fileName)
                        MsgKind.VOICE -> if (file != null) VoiceBubble(file)
                        MsgKind.STICKER -> if (file != null) StickerImage(file, Modifier.size(120.dp))
                        else -> {}
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(formatTime(ti.ts), color = Color(t.secondary), fontSize = 11.sp)
                }
            }
        }
    }

    viewer?.let { (f, vName) -> FileViewer(f, vName) { viewer = null } }

    actionsFor?.let { ti ->
        AlertDialog(
            onDismissRequest = { actionsFor = null },
            title = { Text("") },
            text = {
                Column {
                    Row(Modifier.fillMaxWidth().clickable { toForward = ti; actionsFor = null }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Forward, null, tint = Color(t.accent))
                        Spacer(Modifier.width(14.dp))
                        Text(s["forward"], color = Color(t.text))
                    }
                    Row(Modifier.fillMaxWidth().clickable { toRemove = ti; actionsFor = null }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.Delete, null, tint = Color(0xFFE53935))
                        Spacer(Modifier.width(14.dp))
                        Text(s["trash_remove"], color = Color(0xFFE53935))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actionsFor = null }) { Text(s["close"]) } }
        )
    }

    toRemove?.let { ti ->
        AlertDialog(
            onDismissRequest = { toRemove = null },
            title = { Text(s["trash_remove"] + "?") },
            confirmButton = { TextButton(onClick = { store.removeFromTrash(ti.id); toRemove = null }) { Text(s["delete"], color = Color(0xFFE53935)) } },
            dismissButton = { TextButton(onClick = { toRemove = null }) { Text(s["cancel"]) } }
        )
    }

    toForward?.let { ti ->
        // allowTrash = false: из «Хлама» в «Хлам» пересылать нет смысла.
        ForwardDialog(1, allowTrash = false, onDismiss = { toForward = null }) { targets ->
            scope.launch {
                targets.forEach { chat ->
                    val copy = ti.file?.let { name ->
                        val f = store.media(name)
                        if (f.exists()) withContext(Dispatchers.IO) {
                            runCatching { store.saveMedia(f.readBytes(), name.substringAfterLast('.', "bin")) }.getOrNull()
                        } else null
                    }
                    if (ti.file != null && copy == null) return@forEach
                    node.send(chat, ti.kind, ti.text, copy, ti.fileName)
                }
                toForward = null
                toast(ctx, s["forwarded"])
            }
        }
    }
}
