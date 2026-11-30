package com.illusion.messenger.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Офлайн-расшифровка голосовых сообщений в текст (движок Vosk).
 * Всё распознавание происходит локально на устройстве — ни аудио, ни результат
 * никуда не отправляются. Модель языка скачивается один раз при первом
 * использовании (с предупреждением о размере) и кешируется в filesDir.
 */
object VoiceTranscriber {

    data class ModelInfo(val url: String, val folder: String, val sizeHint: String)

    /** Ключ — код языка приложения (langs.currentCode: "ru"/"en"). */
    val MODELS = mapOf(
        "ru" to ModelInfo("https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip", "vosk-model-small-ru-0.22", "~45 МБ"),
        "en" to ModelInfo("https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip", "vosk-model-small-en-us-0.15", "~40 МБ")
    )

    private val main = Handler(Looper.getMainLooper())
    private val http by lazy { OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(5, TimeUnit.MINUTES).build() }
    private val modelCache = ConcurrentHashMap<String, Model>()

    // Кэш уже распознанного текста по пути к файлу — чтобы повторное открытие чата не гоняло распознавание заново.
    private val textCache = ConcurrentHashMap<String, String>()

    private fun modelsDir(ctx: Context) = File(ctx.filesDir, "vosk-models").also { it.mkdirs() }

    fun isModelReady(ctx: Context, lang: String): Boolean {
        val info = MODELS[lang] ?: return false
        val dir = File(modelsDir(ctx), info.folder)
        if (!dir.isDirectory) return false
        if (File(dir, ".downloading").exists()) return false
        return File(dir, ".ready").exists() || !(dir.list().isNullOrEmpty())
    }

    fun cachedText(file: File): String? = textCache[file.absolutePath]

    /** Скачивает и распаковывает модель языка. onProgress вызывается на главном потоке (0f..1f или -1f). */
    suspend fun downloadModel(ctx: Context, lang: String, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val info = MODELS[lang] ?: error("Неизвестный язык: $lang")
        val dir = modelsDir(ctx)
        val modelDir = File(dir, info.folder)
        val zip = File(dir, "${info.folder}.zip")
        try {
            modelDir.deleteRecursively()
            modelDir.mkdirs()
            File(modelDir, ".downloading").createNewFile()
            val req = Request.Builder().url(info.url).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Пустой ответ сервера")
                val total = body.contentLength().takeIf { it > 0 } ?: -1L
                FileOutputStream(zip).use { out ->
                    body.byteStream().use { inp ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        while (true) {
                            val n = inp.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            val p = if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else -1f
                            main.post { onProgress(p) }
                        }
                    }
                }
            }
            unzip(zip, dir)
            File(modelDir, ".downloading").delete()
            File(modelDir, ".ready").createNewFile()
        } catch (t: Throwable) {
            modelDir.deleteRecursively()
            throw t
        } finally {
            zip.delete()
        }
    }

    private fun unzip(zip: File, destDir: File) {
        val destCanonical = destDir.canonicalPath + File.separator
        ZipInputStream(BufferedInputStream(zip.inputStream())).use { zis ->
            var entry = zis.nextEntry
            val buf = ByteArray(64 * 1024)
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                if (!outFile.canonicalPath.startsWith(destCanonical)) {
                    throw SecurityException("Bad zip entry: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        while (true) {
                            val n = zis.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private fun loadModel(ctx: Context, lang: String): Model = synchronized(modelCache) {
        modelCache[lang]?.let { return it }
        val info = MODELS[lang] ?: error("Неизвестный язык: $lang")
        val dir = File(modelsDir(ctx), info.folder)
        val m = Model(dir.absolutePath)
        modelCache[lang] = m
        return m
    }

    /** Расшифровывает голосовое сообщение (m4a/aac) в текст. null — модель не готова или распознать не удалось. */
    suspend fun transcribe(ctx: Context, audioFile: File, lang: String): String? = withContext(Dispatchers.Default) {
        textCache[audioFile.absolutePath]?.let { return@withContext it }
        if (!isModelReady(ctx, lang)) return@withContext null
        val pcm = decodeToPcm16kMono(audioFile) ?: return@withContext null
        runCatching {
            val model = loadModel(ctx, lang)
            val recognizer = Recognizer(model, 16000f)
            try {
                recognizer.acceptWaveForm(pcm, pcm.size)
                val json = JSONObject(recognizer.finalResult)
                json.optString("text").takeIf { it.isNotBlank() }?.also { textCache[audioFile.absolutePath] = it }
            } finally {
                runCatching { recognizer.close() }
            }
        }.getOrNull()
    }

    /**
     * Декодирует AAC/m4a в 16-битный PCM, моно, 16 кГц — формат, который требует Vosk.
     * Запись в приложении делается в 44.1 кГц (возможно, несколько каналов) — сводим в моно
     * и ресэмплируем простой линейной интерполяцией (для распознавания речи этого достаточно).
     */
    private fun decodeToPcm16kMono(file: File): ByteArray? = runCatching {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { trackIndex = i; format = f; break }
            }
            if (trackIndex < 0 || format == null) return@runCatching null
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@runCatching null
            var srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            var srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            val c = MediaCodec.createDecoderByType(mime)
            codec = c
            c.configure(format, null, null, 0)
            c.start()

            val rawPcm = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEOS = false
            var sawOutputEOS = false
            var iters = 0

            while (!sawOutputEOS && iters++ < 30_000) {
                if (!sawInputEOS) {
                    val inIdx = c.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = c.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            c.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEOS = true
                        } else {
                            c.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = c.dequeueOutputBuffer(bufferInfo, 10_000)
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val nf = c.outputFormat
                    if (nf.containsKey(MediaFormat.KEY_SAMPLE_RATE)) srcRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (nf.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) srcChannels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (outIdx >= 0) {
                    val outBuf = c.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val chunk = ByteArray(bufferInfo.size)
                        outBuf.get(chunk)
                        rawPcm.write(chunk)
                    }
                    c.releaseOutputBuffer(outIdx, false)
                    if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEOS = true
                }
            }

            val raw = rawPcm.toByteArray()
            if (raw.size < 2 || srcRate <= 0 || srcChannels <= 0) return@runCatching null
            val samples = ShortArray(raw.size / 2)
            ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)

            val monoCount = samples.size / srcChannels
            if (monoCount == 0) return@runCatching null
            val mono = if (srcChannels <= 1) samples else ShortArray(monoCount) { i ->
                var sum = 0
                for (ch in 0 until srcChannels) sum += samples[i * srcChannels + ch]
                (sum / srcChannels).toShort()
            }

            val targetRate = 16000
            val resampled = if (srcRate == targetRate) mono else {
                val ratio = srcRate.toDouble() / targetRate
                val outLen = (mono.size / ratio).toInt().coerceAtLeast(1)
                ShortArray(outLen) { i ->
                    val srcPos = i * ratio
                    val i0 = srcPos.toInt().coerceIn(0, mono.size - 1)
                    val i1 = (i0 + 1).coerceAtMost(mono.size - 1)
                    val frac = srcPos - i0
                    (mono[i0] * (1 - frac) + mono[i1] * frac).toInt().toShort()
                }
            }

            val outBytes = ByteBuffer.allocate(resampled.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            resampled.forEach { outBytes.putShort(it) }
            outBytes.array()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }.getOrNull()
}
