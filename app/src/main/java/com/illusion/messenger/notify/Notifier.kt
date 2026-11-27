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
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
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

    // ---------- Звук уведомлений ----------
    /** Ключ звука → файл в res/raw (0 — системный звук или без звука). */
    val SOUNDS: List<Pair<String, Int>> = listOf(
        "illusion" to R.raw.notif_illusion,
        "crystal" to R.raw.notif_crystal,
        "drop" to R.raw.notif_drop,
        "bubble" to R.raw.notif_bubble,
        "echo" to R.raw.notif_echo,
        "neon" to R.raw.notif_neon,
        "default" to 0,
        "silent" to 0
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("illusion", Context.MODE_PRIVATE)
    fun soundKey(ctx: Context): String =
        prefs(ctx).getString("notif_sound", "illusion")?.takeIf { k -> SOUNDS.any { it.first == k } } ?: "illusion"

    fun soundUri(ctx: Context, key: String): Uri? = when (key) {
        "silent" -> null
        "default" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        else -> SOUNDS.firstOrNull { it.first == key }?.second?.takeIf { it != 0 }
            ?.let { Uri.parse("android.resource://${ctx.packageName}/$it") }
    }

    /**
     * В Android 8+ звук канала после создания не меняется — поэтому на каждый звук свой канал,
     * а старые удаляем. Настройки, которые пользователь сделал вручную для канала, при смене звука сбросятся.
     */
    private fun msgChannelId(ctx: Context) = "msg_" + soundKey(ctx)

    private fun ensureMsgChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val id = msgChannelId(ctx)
        nm.notificationChannels.filter { (it.id == CH_MSG || it.id.startsWith("msg_")) && it.id != id }
            .forEach { nm.deleteNotificationChannel(it.id) }
        if (nm.getNotificationChannel(id) != null) return
        nm.createNotificationChannel(NotificationChannel(id, s()["chats"], NotificationManager.IMPORTANCE_HIGH).apply {
            val uri = soundUri(ctx, soundKey(ctx))
            setSound(uri, if (uri == null) null else AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build())
            enableVibration(true)
        })
    }

    fun setSound(ctx: Context, key: String) {
        prefs(ctx).edit().putString("notif_sound", key).apply()
        ensureMsgChannel(ctx)
    }

    private var previewing: android.media.Ringtone? = null
    /** Проиграть звук (при выборе в настройках). */
    fun preview(ctx: Context, key: String) {
        runCatching { previewing?.stop() }
        val uri = soundUri(ctx, key) ?: return
        previewing = runCatching { RingtoneManager.getRingtone(ctx, uri)?.also { it.play() } }.getOrNull()
    }

    fun init(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        ensureMsgChannel(ctx)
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
        ensureMsgChannel(ctx)
        val n = NotificationCompat.Builder(ctx, msgChannelId(ctx))
            .setSmallIcon(R.drawable.ic_notify)
            .apply { if (Build.VERSION.SDK_INT < 26) setSound(soundUri(ctx, soundKey(ctx))) }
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
