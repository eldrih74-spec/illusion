package com.illusion.messenger.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.illusion.messenger.i18n.LocalStrings
import com.illusion.messenger.notify.Notifier
import com.illusion.messenger.ui.icons.Ic

private const val HOUR = 3_600_000L
/** Варианты, как в Telegram. null — навсегда. */
private val MUTE_OPTIONS: List<Pair<String, Long?>> = listOf(
    "mute_1h" to HOUR, "mute_8h" to 8 * HOUR, "mute_1d" to 24 * HOUR, "mute_7d" to 7 * 24 * HOUR, "mute_forever" to null
)

/** «Отключить уведомления»: на час, 8 часов, день, неделю или навсегда. Если чат уже без звука — ещё «Включить». */
@Composable
fun MuteDialog(chatId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s = LocalStrings.current
    val label = Notifier.muteLabel(chatId, s)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s["mute_title"]) },
        text = {
            Column {
                if (label != null) Text(label)
                MUTE_OPTIONS.forEach { (key, ms) ->
                    SettingsItem(Ic.NotificationsOff, s[key]) { Notifier.mute(ctx, chatId, ms); toast(ctx, s["mute_done"]); onDismiss() }
                }
                if (label != null) SettingsItem(Ic.Notifications, s["unmute"]) { Notifier.unmute(ctx, chatId); toast(ctx, s["unmute_done"]); onDismiss() }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(s["cancel"]) } }
    )
}

/** Пункт для настроек чата: показывает состояние и открывает выбор. */
@Composable
fun MuteItem(chatId: String, onClick: () -> Unit) {
    val s = LocalStrings.current
    val label = Notifier.muteLabel(chatId, s)
    SettingsItem(if (label != null) Ic.NotificationsOff else Ic.Notifications, s["mute_item"], label ?: s["mute_on_label"], onClick)
}
