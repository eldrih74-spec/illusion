package com.illusion.messenger.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.data.MsgKind
import com.illusion.messenger.data.MsgStatus

/** Кнопки уведомления: «Ответить» (текст прямо из шторки) и «Прочитано». */
class NotifyActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val peerId = intent.getStringExtra(Notifier.EXTRA_PEER) ?: return
        val app = IllusionApp.instance
        if (app.lock.enabled) { Notifier.cancel(ctx, peerId); return }     // с ПИН-кодом — только из приложения
        when (intent.action) {
            Notifier.ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.KEY_REPLY)?.toString()?.trim()
                val g = app.store.group(peerId)
                if (text.isNullOrEmpty() || (g != null && g.left)) {
                    Notifier.cancel(ctx, peerId)
                    return
                }
                // Отправка ставится в очередь: если собеседник не в сети, сообщение уйдёт, когда он появится
                app.node.send(peerId, MsgKind.TEXT, text)
                markRead(app, peerId)
                // Ответ дописывается в переписку в шторке — без звука
                Notifier.message(ctx, peerId, app.store.chatName(peerId), text, quiet = true, fromMe = true)
            }
            Notifier.ACTION_READ -> {
                markRead(app, peerId)
                Notifier.cancel(ctx, peerId)
            }
        }
    }

    private fun markRead(app: IllusionApp, peerId: String) {
        app.store.clearUnread(peerId)
        app.node.markRead(peerId, app.store.messagesSnapshot().filter { it.peerId == peerId && !it.outgoing && it.status < MsgStatus.READ }.map { it.id })
    }
}
