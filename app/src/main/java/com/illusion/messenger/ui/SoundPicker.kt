package com.illusion.messenger.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.theme.LocalAppTheme
import com.illusion.messenger.ui.icons.Ic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Окно выбора звука: встроенные звуки, свои файлы и «Добавить свой звук».
 * Нажатие на вариант сразу его проигрывает. asAppOption — пункт «Как во всём приложении» (для отдельного чата),
 * тогда onPick получает null.
 */
@Composable
fun SoundPickerDialog(title: String, current: String?, asAppOption: Boolean, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { onDispose { Notifier.stopPreview() } }
    var choice by remember { mutableStateOf(current) }
    val custom = remember { mutableStateListOf<String>().apply { addAll(Notifier.customSounds(ctx)) } }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val key = withContext(Dispatchers.IO) { Notifier.importSound(ctx, uri) }
            if (key == null) toast(ctx, s["sound_too_big"])
            else { if (key !in custom) custom.add(key); choice = key; Notifier.preview(ctx, key) }
        }
    }

    @Composable
    fun option(key: String?, label: String) {
        Row(
            Modifier.fillMaxWidth().clickable { choice = key; key?.let { Notifier.preview(ctx, it) } }.padding(vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = choice == key, onClick = { choice = key; key?.let { Notifier.preview(ctx, it) } })
            Spacer(Modifier.width(6.dp))
            Text(label, color = Color(t.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                if (asAppOption) option(null, s["sound_as_app"] + " · " + Notifier.soundLabel(Notifier.soundKey(ctx), s))
                Notifier.SOUNDS.forEach { (key, _) -> option(key, s["sound_$key"]) }
                if (custom.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    custom.forEach { option(it, Notifier.soundLabel(it, s)) }
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                SettingsItem(Ic.Add, s["sound_add"], s["sound_add_hint"]) { pickFile.launch(arrayOf("audio/*")) }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(choice); onDismiss() }) { Text(s["save"]) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s["cancel"]) } }
    )
}

/** Пункт настроек «Звук уведомлений» для всех чатов. */
@Composable
fun NotificationSoundItem() {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    var current by remember { mutableStateOf(Notifier.soundKey(ctx)) }
    var open by remember { mutableStateOf(false) }
    SettingsItem(Ic.MusicNote, s["notif_sound"], Notifier.soundLabel(current, s)) { open = true }
    if (open) SoundPickerDialog(s["notif_sound"], current, asAppOption = false, onDismiss = { open = false }) { k ->
        if (k != null) { Notifier.setSound(ctx, k); current = k }
    }
}

/** Пункт «Звук уведомлений» для одного чата (профиль собеседника, меню чата). */
@Composable
fun ChatSoundItem(chatId: String) {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    var current by remember(chatId) { mutableStateOf(Notifier.chatSound(ctx, chatId)) }
    var open by remember { mutableStateOf(false) }
    SettingsItem(Ic.MusicNote, s["chat_sound"], current?.let { Notifier.soundLabel(it, s) } ?: s["sound_as_app"]) { open = true }
    if (open) ChatSoundDialog(chatId, onDismiss = { open = false }) { current = it }
}

@Composable
fun ChatSoundDialog(chatId: String, onDismiss: () -> Unit, onChanged: (String?) -> Unit = {}) {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    SoundPickerDialog(s["chat_sound"], Notifier.chatSound(ctx, chatId), asAppOption = true, onDismiss = onDismiss) { k ->
        Notifier.setChatSound(ctx, chatId, k); onChanged(k)
    }
}
