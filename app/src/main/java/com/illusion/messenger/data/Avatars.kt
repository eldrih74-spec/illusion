package com.illusion.messenger.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.mutableStateOf
import java.io.DataOutputStream
import java.nio.ByteBuffer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Аватарки: своя и собеседников. Хранятся в files/avatars/<id>.jpg (квадрат 512×512, JPEG).
 * [version] — состояние Compose: при смене аватарки экраны перерисовываются сами.
 */
object Avatars {
    const val SIZE = 512
    const val MAX_BYTES = 300 * 1024

    // Видео-аватарка: зацикленный фрагмент, разобранный на кадры (как «живая» аватарка в Telegram)
    const val ANIM_MS = 3000L
    const val ANIM_FPS = 12
    const val ANIM_SIZE = 256
    const val MAX_ANIM_BYTES = 2 * 1024 * 1024
    private const val MAX_ANIM_FRAMES = 90
    private val MAGIC = "IAV1".toByteArray()

    class AnimAvatar(val fps: Int, val frames: List<ImageBitmap>, val bytes: Int)

    private lateinit var prefs: SharedPreferences
    private val animateState = mutableStateOf(true)
    /** Двигать видео-аватарки (можно выключить для экономии заряда). */
    var animate: Boolean
        get() = animateState.value
        set(v) { animateState.value = v; prefs.edit().putBoolean("anim_avatars", v).apply() }

    // Кадры держим в памяти не больше 48 МБ (≈10 видео-аватарок), остальное — с диска по мере надобности
    private val animCache = object : LruCache<String, AnimAvatar>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: AnimAvatar) = value.bytes
    }

    private lateinit var dir: File
    private val main = Handler(Looper.getMainLooper())
    private val ioLock = Any()
    private val cache = object : LruCache<String, ImageBitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width.toLong() * value.height.toLong() * 4L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
    }
    private val hashes = ConcurrentHashMap<String, String>()
    val version = mutableStateMapOf<String, Int>()

    fun init(ctx: Context) {
        dir = File(ctx.filesDir, "avatars").apply { mkdirs() }
        prefs = ctx.getSharedPreferences("illusion", Context.MODE_PRIVATE)
        animateState.value = prefs.getBoolean("anim_avatars", true)
    }

    private fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(80)
    fun file(id: String): File = File(dir, safe(id) + ".jpg")
    fun has(id: String) = file(id).exists()
    fun animFile(id: String): File = File(dir, safe(id) + ".anim")
    fun hasAnim(id: String) = animFile(id).exists()
    fun animBytes(id: String): ByteArray? = synchronized(ioLock) {
        runCatching { animFile(id).takeIf { it.exists() }?.readBytes() }.getOrNull()
    }

    /** SHA-256 файла; "" — аватарки нет. */
    fun hash(id: String): String = synchronized(ioLock) {
        hashes[id]?.let { return it }
        val f = file(id)
        if (!f.exists()) return ""
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(f.readBytes())
            animFile(id).takeIf { it.exists() }?.let { md.update("anim".toByteArray()); md.update(it.readBytes()) }
            val h = md.digest().joinToString("") { "%02x".format(it) }
            hashes[id] = h
            h
        }.getOrDefault("")
    }

    fun bytes(id: String): ByteArray? = synchronized(ioLock) {
        runCatching { file(id).takeIf { it.exists() }?.readBytes() }.getOrNull()
    }

    /** Картинка для экрана. Вызывать внутри композиции: чтение [version] подписывает экран на изменения. */
    fun image(id: String): ImageBitmap? = runCatching {
        val v = version[id] ?: 0
        val key = "$id:$v"
        cache.get(key)?.let { return it }
        val f = file(id)
        if (!f.exists()) return null
        val bmp = BitmapFactory.decodeFile(f.absolutePath) ?: return null
        bmp.asImageBitmap().also { img ->
            cache.snapshot().keys.filter { it.startsWith("$id:") }.forEach { cache.remove(it) }
            cache.put(key, img)
        }
    }.getOrNull()

    /** Сохранить. Проверяем, что это правда картинка, и пережимаем её сами — чужим байтам не доверяем. */
    fun save(id: String, data: ByteArray, keepAnim: Boolean = false): Boolean = synchronized(ioLock) {
        runCatching {
            if (data.isEmpty() || data.size > MAX_BYTES * 4) return false
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            if (bounds.outWidth !in 16..2048 || bounds.outHeight !in 16..2048) return false
            var sample = 1
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > SIZE * 2) sample *= 2
            val src = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return false
            val side = minOf(src.width, src.height)
            if (side < 16) return false
            val crop = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            val sq = if (side == SIZE) crop else Bitmap.createScaledBitmap(crop, SIZE, SIZE, true)
            val out = ByteArrayOutputStream().also { sq.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
            val tmp = File(dir, safe(id) + ".tmp")
            tmp.writeBytes(out)
            if (!tmp.renameTo(file(id))) { file(id).delete(); tmp.renameTo(file(id)) }
            if (!keepAnim) animFile(id).delete()     // новое фото заменяет видео-аватарку
            changed(id)
            true
        }.getOrDefault(false)
    }

    fun remove(id: String) = synchronized(ioLock) {
        val a = file(id).delete()
        val b = animFile(id).delete()
        if (a || b) changed(id)
    }

    private fun changed(id: String) {
        hashes.remove(id)
        cache.snapshot().keys.filter { it.startsWith("$id:") }.forEach { cache.remove(it) }
        animCache.snapshot().keys.filter { it.startsWith("$id:") }.forEach { animCache.remove(it) }
        main.post { version[id] = (version[id] ?: 0) + 1 }
    }

    // ---------------- Видео-аватарки ----------------
    // Формат файла: "IAV1", fps (int), число кадров (int), затем для каждого кадра: длина (int) + JPEG.

    /** Разобрать и проверить файл. null — повреждён или подозрительный (чужим данным не доверяем). */
    private fun parse(data: ByteArray): Pair<Int, List<ByteArray>>? = try {
        val bb = ByteBuffer.wrap(data)
        val m = ByteArray(4).also { bb.get(it) }
        if (!m.contentEquals(MAGIC)) null else {
            val fps = bb.int
            val n = bb.int
            if (fps !in 1..30 || n !in 2..MAX_ANIM_FRAMES) null else {
                val frames = ArrayList<ByteArray>(n)
                repeat(n) {
                    val len = bb.int
                    if (len <= 0 || len > 256 * 1024 || len > bb.remaining()) throw IllegalArgumentException("bad frame")
                    frames.add(ByteArray(len).also { bb.get(it) })
                }
                if (bb.hasRemaining()) null else fps to frames
            }
        }
    } catch (e: Exception) { null }

    /** Сохранить видео-аватарку (свою или полученную). Первый кадр становится обычным фото — для старых версий. */
    fun saveAnim(id: String, data: ByteArray): Boolean = synchronized(ioLock) {
        runCatching {
            if (data.size > MAX_ANIM_BYTES) return false
            val (_, frames) = parse(data) ?: return false
            for (f in frames) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(f, 0, f.size, o)
                if (o.outWidth !in 16..512 || o.outHeight !in 16..512) return false
            }
            val tmp = File(dir, safe(id) + ".anim.tmp")
            tmp.writeBytes(data)
            val ok = save(id, frames[0], keepAnim = true)
            if (!ok) { tmp.delete(); return false }
            if (!tmp.renameTo(animFile(id))) { animFile(id).delete(); tmp.renameTo(animFile(id)) }
            changed(id)
            true
        }.getOrDefault(false)
    }

    fun cachedAnim(id: String): AnimAvatar? = animCache.get("$id:${version[id] ?: 0}")

    /** Загрузить кадры (с диска, в фоновом потоке). [v] — версия с главного потока, чтобы не читать SnapshotStateMap в фоне. */
    fun loadAnim(id: String, v: Int = 0): AnimAvatar? = runCatching {
        val key = "$id:$v"
        animCache.get(key)?.let { return it }
        val data = synchronized(ioLock) { animBytes(id) } ?: return null
        val (fps, frames) = parse(data) ?: return null
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }   // вдвое меньше памяти
        var bytes = 0
        val imgs = frames.mapNotNull { f ->
            BitmapFactory.decodeByteArray(f, 0, f.size, opts)?.also { bytes += it.byteCount }?.asImageBitmap()
        }
        if (imgs.size < 2) return null
        AnimAvatar(fps, imgs, bytes).also { animCache.put(key, it) }
    }.getOrNull()

    private fun square(src: Bitmap, size: Int): Bitmap {
        val side = minOf(src.width, src.height)
        val crop = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        return Bitmap.createScaledBitmap(crop, size, size, true)
    }

    private fun frameAt(r: MediaMetadataRetriever, ms: Long): Bitmap? {
        val us = ms * 1000
        return if (Build.VERSION.SDK_INT >= 27) r.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, 720, 720)
        else r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
    }

    fun videoDurationMs(ctx: Context, uri: Uri): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) { 0L } finally { runCatching { r.release() } }
    }

    /** Один кадр-превью (для выбора начала фрагмента). */
    fun videoFrame(ctx: Context, uri: Uri, ms: Long, size: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            frameAt(r, ms)?.let { square(it, size) }
        } catch (e: Throwable) { null } finally { runCatching { r.release() } }
    }

    /** Видео → файл видео-аватарки: 3 секунды с [startMs], 12 кадров/с, квадрат 256×256. */
    fun encodeVideo(ctx: Context, uri: Uri, startMs: Long, progress: (Float) -> Unit): ByteArray? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (dur <= 0) return null
            val start = startMs.coerceIn(0L, (dur - 200).coerceAtLeast(0L))
            val len = minOf(ANIM_MS, dur - start)
            val n = (len * ANIM_FPS / 1000).toInt().coerceIn(2, MAX_ANIM_FRAMES)
            val frames = ArrayList<ByteArray>(n)
            var last: ByteArray? = null
            for (i in 0 until n) {
                val bmp = frameAt(r, start + i * 1000L / ANIM_FPS)
                val jpg = bmp?.let { b ->
                    ByteArrayOutputStream().also { square(b, ANIM_SIZE).compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
                } ?: last                                    // кадр не достался — повторяем предыдущий
                if (jpg != null) { frames.add(jpg); last = jpg }
                progress((i + 1f) / n)
            }
            if (frames.size < 2) return null
            val out = ByteArrayOutputStream()
            DataOutputStream(out).apply {
                write(MAGIC); writeInt(ANIM_FPS); writeInt(frames.size)
                frames.forEach { writeInt(it.size); write(it) }
                flush()
            }
            out.toByteArray().takeIf { it.size <= MAX_ANIM_BYTES }
        } catch (e: Throwable) { null } finally { runCatching { r.release() } }
    }
}
