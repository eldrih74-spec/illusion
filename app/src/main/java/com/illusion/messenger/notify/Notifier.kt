package com.illusion.messenger.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.R
import com.illusion.messenger.i18n.Strings
import com.illusion.messenger.ui.MainActivity

object Notifier {
    const val CH_MSG = "messages"
    const val CH_SVC = "service"
    const val CH_CALL = "calls"
    const val CALL_ID = 2
    const val SERVICE_ID = 1
    const val EXTRA_PEER = "peer"

    private fun s() = Strings(IllusionApp.instance.langs.current.strings)

    fun init(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_MSG, s()["chats"], NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_SVC, s()["bg_mode"], NotificationManager.IMPORTANCE_MIN).apply {
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_CALL, s()["calls"], NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null)           // мелодию играет CallManager
            enableVibration(true)
        })
    }

    private fun openIntent(ctx: Context, peerId: String?): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (peerId != null) putExtra(EXTRA_PEER, peerId)
        }
        return PendingIntent.getActivity(ctx, peerId?.hashCode() ?: 0, i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun serviceNotification(ctx: Context): Notification =
        NotificationCompat.Builder(ctx, CH_SVC)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(s()["app_name"])
            .setContentText(s()["bg_running"])
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent(ctx, null))
            .build()

    /** Уведомление о сообщении. При включённом ПИН-коде текст скрыт. */
    @SuppressLint("MissingPermission")
    fun message(ctx: Context, peerId: String, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val app = IllusionApp.instance
        val hidden = app.lock.enabled
        val count = app.store.unread[peerId] ?: 1
        val body = if (hidden) s()["new_message"] else if (count > 1) "$text  (+${count - 1})" else text
        val n = NotificationCompat.Builder(ctx, CH_MSG)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF6FB7FF.toInt())
            .setContentTitle(if (hidden) s()["app_name"] else title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, peerId))
            .build()
        NotificationManagerCompat.from(ctx).notify(peerId.hashCode(), n)
    }

    fun cancel(ctx: Context, peerId: String) = NotificationManagerCompat.from(ctx).cancel(peerId.hashCode())

    /** Входящий звонок: полноэкранное уведомление (покажется даже на заблокированном экране). */
    @SuppressLint("MissingPermission")
    fun incomingCall(ctx: Context, peerId: String, name: String, video: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val pi = openIntent(ctx, null)
        val n = NotificationCompat.Builder(ctx, CH_CALL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF6FB7FF.toInt())
            .setContentTitle(name)
            .setContentText(if (video) s()["incoming_video"] else s()["incoming_audio"])
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        NotificationManagerCompat.from(ctx).notify(CALL_ID, n)
    }

    fun cancelCall(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(CALL_ID)
}
