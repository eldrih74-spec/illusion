package com.illusion.messenger.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.theme.LocalAppTheme

/** Пункт настроек «Звук уведомлений» и окно выбора: нажатие на вариант сразу его проигрывает. */
@Composable
fun NotificationSoundItem() {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    val t = LocalAppTheme.current
    var current by remember { mutableStateOf(Notifier.soundKey(ctx)) }
    var open by remember { mutableStateOf(false) }

    SettingsItem(Icons.Outlined.MusicNote, s["notif_sound"], s["sound_" + current]) { open = true }

    if (open) {
        var choice by remember { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(s["notif_sound"]) },
            text = {
                Column {
                    Notifier.SOUNDS.forEach { (key, _) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { choice = key; Notifier.preview(ctx, key) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = choice == key, onClick = { choice = key; Notifier.preview(ctx, key) })
                            Spacer(Modifier.width(6.dp))
                            Text(s["sound_$key"], color = Color(t.text))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { Notifier.setSound(ctx, choice); current = choice; open = false }) { Text(s["save"]) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(s["cancel"]) } }
        )
    }
}
