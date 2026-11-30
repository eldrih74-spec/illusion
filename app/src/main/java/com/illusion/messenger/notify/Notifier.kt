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
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import androidx.core.content.ContextCompat
import com.illusion.messenger.IllusionApp
import com.illusion.messenger.R
import com.illusion.messenger.i18n.Strings
import com.illusion.messenger.ui.MainActivity

object Notifier {
    const val CH_MSG = "messages"
    const val CH_SVC = "service"
    const val CH_CALL = "calls"
    const val CH_UPDATE = "updates"
    const val CALL_ID = 2
    const val UPDATE_ID = 3
    const val SERVICE_ID = 1
    const val EXTRA_PEER = "peer"
    const val EXTRA_UPDATE = "open_update"

    private fun s() = IllusionApp.instance.langs.currentStringsSnapshot()

    // ---------- Звук уведомлений ----------
    /** Встроенные звуки: ключ → файл в res/raw (0 — системный звук или без звука). */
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
    /** Свой звук: ключ "file:<имя>", файл лежит в files/sounds. */
    const val FILE_PREFIX = "file:"
    const val MAX_SOUND_BYTES = 2L * 1024 * 1024
    private const val CH_QUIET = "msg_quiet"       // без звука: звук играет само приложение

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("illusion", Context.MODE_PRIVATE)
    fun soundsDir(ctx: Context) = java.io.File(ctx.filesDir, "sounds").apply { mkdirs() }

    private fun valid(ctx: Context, k: String?): Boolean = k != null &&
        (SOUNDS.any { it.first == k } || (k.startsWith(FILE_PREFIX) && java.io.File(soundsDir(ctx), k.removePrefix(FILE_PREFIX)).exists()))

    /** Общий звук всех чатов. */
    fun soundKey(ctx: Context): String = prefs(ctx).getString("notif_sound", "illusion")?.takeIf { valid(ctx, it) } ?: "illusion"

    /** Свой звук чата; null — как во всём приложении. */
    fun chatSound(ctx: Context, chatId: String): String? =
        prefs(ctx).getString("chat_sound_$chatId", null)?.takeIf { valid(ctx, it) }

    fun setChatSound(ctx: Context, chatId: String, key: String?) {
        prefs(ctx).edit().apply { if (key == null) remove("chat_sound_$chatId") else putString("chat_sound_$chatId", key) }.apply()
    }

    /** Подпись звука для экрана. */
    fun soundLabel(key: String, s: Strings): String =
        if (key.startsWith(FILE_PREFIX)) "🎵 " + key.removePrefix(FILE_PREFIX).substringBeforeLast('.') else s["sound_$key"]

    /** Свои звуки, которые уже добавлены. */
    fun customSounds(ctx: Context): List<String> =
        soundsDir(ctx).listFiles()?.filter { it.isFile }?.sortedBy { it.name }?.map { FILE_PREFIX + it.name } ?: emptyList()

    /** Скопировать выбранный аудиофайл к себе (до 2 МБ). Возвращает ключ или null. */
    fun importSound(ctx: Context, uri: Uri): String? = runCatching {
        val cr = ctx.contentResolver
        val raw = cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "sound.mp3"
        val clean = raw.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").take(60)
        val name = if (clean.isBlank() || clean == "." || clean == "..") "sound.mp3" else clean
        val bytes = cr.openInputStream(uri)?.use { inp ->
            val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16384); var total = 0L
            while (true) { val n = inp.read(buf); if (n < 0) break; total += n; if (total > MAX_SOUND_BYTES) return null; out.write(buf, 0, n) }
            out.toByteArray()
        } ?: return null
        java.io.File(soundsDir(ctx), name).writeBytes(bytes)
        FILE_PREFIX + name
    }.getOrNull()

    fun soundUri(ctx: Context, key: String): Uri? = when {
        key == "silent" -> null
        key == "default" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        key.startsWith(FILE_PREFIX) -> Uri.fromFile(java.io.File(soundsDir(ctx), key.removePrefix(FILE_PREFIX)))
        else -> SOUNDS.firstOrNull { it.first == key }?.second?.takeIf { it != 0 }
            ?.let { Uri.parse("android.resource://${ctx.packageName}/$it") }
    }

    /**
     * В Android 8+ звук канала после создания не меняется — поэтому для общего встроенного звука свой канал,
     * а старые удаляем. Для звуков отдельных чатов и своих файлов — тихий канал, звук играет само приложение.
     */
    private fun msgChannelId(ctx: Context): String = soundKey(ctx).let { if (it.startsWith(FILE_PREFIX)) CH_QUIET else "msg_$it" }

    private fun ensureMsgChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_QUIET) == null)
            nm.createNotificationChannel(NotificationChannel(CH_QUIET, s()["chats"], NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null); enableVibration(true)
            })
        val id = msgChannelId(ctx)
        nm.notificationChannels.filter { (it.id == CH_MSG || it.id.startsWith("msg_")) && it.id != id && it.id != CH_QUIET }
            .forEach { nm.deleteNotificationChannel(it.id) }
        if (id == CH_QUIET || nm.getNotificationChannel(id) != null) return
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

    // ---------- Отключение уведомлений чата (как в Telegram) ----------
    /** Чат → до какого момента без уведомлений (Long.MAX_VALUE — навсегда). Состояние Compose: списки обновляются сами. */
    val muteUntil = androidx.compose.runtime.mutableStateMapOf<String, Long>()
    const val FOREVER = Long.MAX_VALUE

    private fun loadMutes(ctx: Context) {
        val p = prefs(ctx); val now = System.currentTimeMillis()
        p.all.forEach { (k, v) ->
            if (k.startsWith("mute_") && v is Long) {
                if (v == FOREVER || v > now) muteUntil[k.removePrefix("mute_")] = v else p.edit().remove(k).apply()
            }
        }
    }

    fun isMuted(chatId: String): Boolean {
        val u = muteUntil[chatId] ?: return false
        return u == FOREVER || u > System.currentTimeMillis()
    }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private fun onMain(block: () -> Unit) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) block() else main.post(block)
    }

    /** durationMs == null — навсегда. */
    fun mute(ctx: Context, chatId: String, durationMs: Long?) {
        val until = durationMs?.let { System.currentTimeMillis() + it } ?: FOREVER
        onMain { muteUntil[chatId] = until }
        prefs(ctx).edit().putLong("mute_$chatId", until).apply()
        cancel(ctx, chatId)
    }

    fun unmute(ctx: Context, chatId: String) {
        onMain { muteUntil.remove(chatId) }
        prefs(ctx).edit().remove("mute_$chatId").apply()
    }

    /** «Без звука до 18:30» / «до 3 дек. 18:30» / «навсегда»; null — уведомления включены. */
    fun muteLabel(chatId: String, s: Strings): String? {
        if (!isMuted(chatId)) return null
        val u = muteUntil[chatId] ?: return null
        if (u == FOREVER) return s["mute_forever_label"]
        val now = java.util.Calendar.getInstance(); val c = java.util.Calendar.getInstance().apply { timeInMillis = u }
        val sameDay = now.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) &&
            now.get(java.util.Calendar.DAY_OF_YEAR) == c.get(java.util.Calendar.DAY_OF_YEAR)
        val fmt = java.text.SimpleDateFormat(if (sameDay) "HH:mm" else "d MMM HH:mm", java.util.Locale.getDefault())
        return s["mute_until"] + " " + fmt.format(java.util.Date(u))
    }

    private var player: android.media.MediaPlayer? = null

    /** Проиграть звук. respectSilent — не играть в беззвучном режиме и при «Не беспокоить». */
    fun play(ctx: Context, key: String, respectSilent: Boolean) {
        val uri = soundUri(ctx, key) ?: return
        if (respectSilent) {
            val am = ctx.getSystemService(android.media.AudioManager::class.java)
            if (am.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) return
        }
        runCatching { player?.release() }
        player = null
        val mp = android.media.MediaPlayer()
        try {
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            mp.setDataSource(ctx, uri)
            mp.setOnCompletionListener { p -> runCatching { p.release() }; if (player === p) player = null }
            mp.setOnErrorListener { p, _, _ -> runCatching { p.release() }; if (player === p) player = null; true }
            mp.prepare()
            mp.start()
            player = mp
        } catch (_: Throwable) {
            runCatching { mp.release() }
        }
    }

    /** Проиграть звук при выборе в настройках. */
    fun preview(ctx: Context, key: String) = play(ctx, key, respectSilent = false)

    /** Остановить предпрослушивание звука (например, при закрытии диалога). */
    fun stopPreview() {
        runCatching { player?.release() }
        player = null
    }

    fun init(ctx: Context) {
        loadMutes(ctx)
        cancelService(ctx)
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
        ensureUpdateChannel(ctx)
    }

    private fun ensureUpdateChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_UPDATE) == null) {
            nm.createNotificationChannel(NotificationChannel(CH_UPDATE, s()["updates_channel"], NotificationManager.IMPORTANCE_HIGH))
        }
    }

    private fun openIntent(ctx: Context, peerId: String?, openUpdate: Boolean = false): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (peerId != null) putExtra(EXTRA_PEER, peerId)
            if (openUpdate) putExtra(EXTRA_UPDATE, true)
        }
        val reqCode = when {
            openUpdate -> UPDATE_ID
            peerId != null -> peerId.hashCode()
            else -> 0
        }
        return PendingIntent.getActivity(ctx, reqCode, i,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun serviceNotification(ctx: Context): Notification =
        NotificationCompat.Builder(ctx, CH_SVC)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(s()["app_name"])
            .setContentText(s()["bg_running"])
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(openIntent(ctx, null))
            .build()

    // ---------- Сообщения ----------
    const val ACTION_REPLY = "com.illusion.messenger.REPLY"
    const val ACTION_READ = "com.illusion.messenger.READ"
    const val KEY_REPLY = "reply_text"

    private fun me(): Person = Person.Builder().setName(s()["you"]).setKey("me").build()

    private fun personFor(id: String, name: String): Person {
        val b = Person.Builder().setName(name).setKey(id)
        runCatching {
            val f = com.illusion.messenger.data.Avatars.file(id)
            if (f.exists() && f.length() > 0L) {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(f.absolutePath, bounds)
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    var sample = 1
                    while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                    android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)?.let { bmp ->
                        val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, 128, 128, true)
                        b.setIcon(IconCompat.createWithAdaptiveBitmap(scaled))
                        if (scaled !== bmp) bmp.recycle()
                    }
                }
            }
        }
        return b.build()
    }

    @SuppressLint("MissingPermission")
    private fun activeStyle(ctx: Context, peerId: String): NotificationCompat.MessagingStyle? {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val n = nm.activeNotifications.firstOrNull { it.id == peerId.hashCode() }?.notification ?: return null
        return NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
    }

    private fun actionIntent(ctx: Context, action: String, peerId: String, mutable: Boolean): PendingIntent {
        val i = Intent(ctx, NotifyActionReceiver::class.java).setAction(action).putExtra(EXTRA_PEER, peerId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, (action + peerId).hashCode(), i, flags)
    }

    /**
     * Уведомление о сообщении: переписка в стиле мессенджера, кнопки «Ответить» и «Прочитано».
     * При включённом ПИН-коде текст скрыт, а ответить из шторки нельзя.
     * quiet = true — обновить уведомление без звука (после ответа из шторки).
     */
    @SuppressLint("MissingPermission")
    fun message(ctx: Context, peerId: String, title: String, text: String, quiet: Boolean = false, fromMe: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        // Чат без уведомлений: ничего не показываем (непрочитанные всё равно считаются, как в Telegram)
        if (!quiet && isMuted(peerId)) return
        val app = IllusionApp.instance
        val hidden = app.lock.enabled
        ensureMsgChannel(ctx)
        val chatKey = chatSound(ctx, peerId)
        val effective = chatKey ?: soundKey(ctx)
        val manual = chatKey != null || effective.startsWith(FILE_PREFIX)
        val channel = if (manual) CH_QUIET else msgChannelId(ctx)

        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF6FB7FF.toInt())
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(quiet)
            .setContentIntent(openIntent(ctx, peerId))
        if (quiet) b.setSilent(true)
        if (Build.VERSION.SDK_INT < 26 && !manual && !quiet) b.setSound(soundUri(ctx, effective))

        if (hidden) {
            val count = app.store.unread[peerId] ?: 1
            b.setContentTitle(s()["app_name"]).setContentText(s()["new_message"] + if (count > 1) " ($count)" else "")
        } else {
            val isGroup = app.store.isGroup(peerId)
            val style = activeStyle(ctx, peerId) ?: NotificationCompat.MessagingStyle(me())
            if (isGroup) { style.conversationTitle = app.store.chatName(peerId); style.isGroupConversation = true }
            val senderName = if (isGroup) title.substringAfterLast(" · ", title) else title
            style.addMessage(text, System.currentTimeMillis(), if (fromMe) null else personFor(if (isGroup) "$peerId:$senderName" else peerId, senderName))
            while (style.messages.size > 8) style.messages.removeAt(0)
            b.setStyle(style).setContentTitle(if (isGroup) app.store.chatName(peerId) else title).setContentText(text)
            val remote = RemoteInput.Builder(KEY_REPLY).setLabel(s()["reply_hint"]).build()
            b.addAction(NotificationCompat.Action.Builder(R.drawable.ic_notify, s()["reply"], actionIntent(ctx, ACTION_REPLY, peerId, true))
                .addRemoteInput(remote).setAllowGeneratedReplies(true)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).setShowsUserInterface(false).build())
            b.addAction(NotificationCompat.Action.Builder(R.drawable.ic_notify, s()["mark_read"], actionIntent(ctx, ACTION_READ, peerId, false))
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build())
        }
        runCatching { NotificationManagerCompat.from(ctx).notify(peerId.hashCode(), b.build()) }
        if (manual && !quiet) play(ctx, effective, respectSilent = true)
    }

    fun cancel(ctx: Context, peerId: String) = runCatching { NotificationManagerCompat.from(ctx).cancel(peerId.hashCode()) }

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
        runCatching { NotificationManagerCompat.from(ctx).notify(CALL_ID, n) }
    }

    fun cancelCall(ctx: Context) = runCatching { NotificationManagerCompat.from(ctx).cancel(CALL_ID) }

    /** Системное уведомление о выходе новой версии приложения. */
    @SuppressLint("MissingPermission")
    fun updateAvailable(ctx: Context, version: String, notes: String = "") {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureUpdateChannel(ctx)
        val str = s()
        val body = str["update_banner_text"].replace("%s", version)
        val b = NotificationCompat.Builder(ctx, CH_UPDATE)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(0xFF6FB7FF.toInt())
            .setContentTitle(str["update_banner_title"])
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent(ctx, null, openUpdate = true))
        val cleanNotes = notes.trim()
        if (cleanNotes.isNotEmpty()) {
            b.setStyle(NotificationCompat.BigTextStyle().bigText("$body\n\n${cleanNotes.take(400)}"))
        }
        runCatching { NotificationManagerCompat.from(ctx).notify(UPDATE_ID, b.build()) }
    }

    fun cancelUpdate(ctx: Context) = runCatching { NotificationManagerCompat.from(ctx).cancel(UPDATE_ID) }

    fun cancelService(ctx: Context) = runCatching { NotificationManagerCompat.from(ctx).cancel(SERVICE_ID) }
}
