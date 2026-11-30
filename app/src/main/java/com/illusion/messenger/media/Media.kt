package com.illusion.messenger.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File

object Images {
    // Лимит по весу в памяти (~32 МБ), а не по числу элементов — исключает OOM при пролистывании фото
    private val cache = object : LruCache<String, ImageBitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width.toLong() * value.height.toLong() * 4L).coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
    }

    fun load(file: File, max: Int): ImageBitmap? = runCatching {
        val limit = max.coerceAtLeast(16)
        val key = "${file.absolutePath}:$limit"
        cache.get(key)?.let { return it }
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / (sample * 2), bounds.outHeight / (sample * 2)) >= limit) sample *= 2
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        bmp.asImageBitmap().also { cache.put(key, it) }
    }.getOrNull()

    fun videoThumb(file: File): ImageBitmap? {
        val key = "thumb:${file.absolutePath}"
        cache.get(key)?.let { return it }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            r.getFrameAtTime(0)?.asImageBitmap()?.also { cache.put(key, it) }
        } catch (e: Throwable) { null } finally { runCatching { r.release() } }
    }

    fun durationMs(file: File): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.absolutePath)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) { 0L } finally { runCatching { r.release() } }
    }

    private fun decodeDownsampledUri(ctx: Context, uri: Uri, maxDim: Int): Bitmap? {
        val safeMax = maxDim.coerceAtLeast(1)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > safeMax) sample *= 2
        return ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }

    /** Картинка из галереи → квадрат size×size (центр-кроп, с учётом поворота фото). */
    fun loadSquare(ctx: Context, uri: Uri, size: Int): Bitmap? {
        val safeSize = size.coerceAtLeast(1)
        return try {
            val src: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val minSide = minOf(info.size.width, info.size.height)
                    if (minSide > safeSize * 2) d.setTargetSampleSize((minSide / safeSize / 2 * 2).coerceAtLeast(1))
                }
            } else {
                decodeDownsampledUri(ctx, uri, safeSize * 2) ?: return null
            }
            val side = minOf(src.width, src.height)
            if (side <= 0) return null
            val crop = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
            Bitmap.createScaledBitmap(crop, safeSize, safeSize, true)
        } catch (e: Throwable) { null }
    }

    /** Фото из галереи → JPEG, длинная сторона не больше max (поворот учитывается на Android 9+). */
    fun compressPhoto(ctx: Context, uri: Uri, max: Int = 2560): ByteArray? = try {
        val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val big = maxOf(info.size.width, info.size.height)
                if (big > max) {
                    val k = max.toFloat() / big
                    d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
                }
            }
        } else {
            decodeDownsampledUri(ctx, uri, max)
        }
        bmp?.let { b -> ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray() }
    } catch (e: Throwable) { null }

    fun displayName(ctx: Context, uri: Uri): String? = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /** Прочитать не больше limit байт; null, если файл больше или недоступен. */
    fun readLimited(ctx: Context, uri: Uri, limit: Long): ByteArray? = runCatching {
        val input = ctx.contentResolver.openInputStream(uri) ?: return@runCatching null
        input.use {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                total += n
                if (total > limit) return@runCatching null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }.getOrNull()

    fun humanSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> "%.1f MB".format(bytes / 1024f / 1024f)
        bytes >= 1024 -> "%d KB".format(bytes / 1024)
        else -> "$bytes B"
    }

    fun toPng(b: Bitmap): ByteArray =
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    @Suppress("DEPRECATION")
    fun toWebp(b: Bitmap): ByteArray = ByteArrayOutputStream().also {
        b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 90, it)
    }.toByteArray()
}

/** Запись голосовых (AAC, 64 кбит/с — ~0,5 МБ в минуту). */
class VoiceRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null

    fun start(): Boolean {
        cancel()
        val f = File(ctx.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        @Suppress("DEPRECATION")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(64_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            rec = r; file = f
            true
        } catch (e: Exception) {
            runCatching { r.release() }
            f.delete()
            rec = null; file = null
            false
        }
    }

    fun stop(): File? {
        val r = rec ?: return null
        rec = null
        return try { r.stop(); file } catch (e: Exception) { file?.delete(); null } finally { runCatching { r.release() }; file = null }
    }

    fun cancel() {
        val r = rec ?: return
        rec = null
        runCatching { r.stop() }
        runCatching { r.release() }
        file?.delete()
        file = null
    }
}

/** Один плеер голосовых на всё приложение (как в Telegram — играет одно сообщение). */
/** Общая скорость для голосовых и видео-сообщений: 1x / 1.5x / 2x, как в Telegram. Одна настройка на всё. */
object PlaybackSpeed {
    var value by mutableStateOf(1f)
        private set
    fun cycle() { value = when (value) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f } }
}

object AudioPlayer {
    var current by mutableStateOf<String?>(null)
        private set
    val speed: Float get() = PlaybackSpeed.value
    private var mp: MediaPlayer? = null

    fun toggle(file: File) {
        val same = current == file.absolutePath
        stop()
        if (same) return
        val p = MediaPlayer()
        try {
            p.setDataSource(file.absolutePath)
            p.setOnCompletionListener { this@AudioPlayer.stop() }
            p.setOnErrorListener { _, _, _ -> this@AudioPlayer.stop(); true }
            p.prepare()
            p.start()
            applySpeed(p)
            mp = p
            current = file.absolutePath
        } catch (e: Exception) {
            runCatching { p.release() }
            stop()
        }
    }

    /** Переключает общую скорость по кругу 1x → 1.5x → 2x → 1x и применяет сразу, если что-то играет. */
    fun cycleSpeed() {
        PlaybackSpeed.cycle()
        mp?.let { applySpeed(it) }
    }

    private fun applySpeed(p: MediaPlayer) {
        try { p.playbackParams = p.playbackParams.setSpeed(speed) } catch (e: Exception) {}
    }

    fun stop() {
        runCatching { mp?.release() }
        mp = null
        current = null
    }

    fun position(): Float = try {
        mp?.let { if (it.duration > 0) it.currentPosition.toFloat() / it.duration else 0f } ?: 0f
    } catch (e: Exception) { 0f }
}
