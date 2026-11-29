package com.illusion.messenger.voice

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

    private val http by lazy { OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(5, TimeUnit.MINUTES).build() }
    private val modelCache = mutableMapOf<String, Model>()

    // Кэш уже распознанного текста по пути к файлу — чтобы повторное открытие чата не гоняло распознавание заново.
    private val textCache = mutableMapOf<String, String>()

    private fun modelsDir(ctx: Context) = File(ctx.filesDir, "vosk-models").also { it.mkdirs() }

    fun isModelReady(ctx: Context, lang: String): Boolean {
        val info = MODELS[lang] ?: return false
        return File(modelsDir(ctx), info.folder).exists()
    }

    fun cachedText(file: File): String? = textCache[file.absolutePath]

    /** Скачивает и распаковывает модель языка. onProgress в диапазоне 0f..1f (−1f, если сервер не сообщил размер). */
    suspend fun downloadModel(ctx: Context, lang: String, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val info = MODELS[lang] ?: error("Неизвестный язык: $lang")
        val dir = modelsDir(ctx)
        val zip = File(dir, "${info.folder}.zip")
        try {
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
                            onProgress(if (total > 0) (read.toFloat() / total).coerceIn(0f, 1f) else -1f)
                        }
                    }
                }
            }
            unzip(zip, dir)
        } finally {
            zip.delete()
        }
    }

    private fun unzip(zip: File, destDir: File) {
        ZipInputStream(zip.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(destDir, entry.name)
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        val buf = ByteArray(64 * 1024)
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

    private fun loadModel(ctx: Context, lang: String): Model {
        modelCache[lang]?.let { return it }
        val info = MODELS[lang] ?: error("Неизвестный язык: $lang")
        val dir = File(modelsDir(ctx), info.folder)
        return Model(dir.absolutePath).also { modelCache[lang] = it }
    }

    /** Расшифровывает голосовое сообщение (m4a/aac) в текст. null — модель не готова или распознать не удалось. */
    suspend fun transcribe(ctx: Context, audioFile: File, lang: String): String? = withContext(Dispatchers.Default) {
        textCache[audioFile.absolutePath]?.let { return@withContext it }
        if (!isModelReady(ctx, lang)) return@withContext null
        val pcm = decodeToPcm16kMono(audioFile) ?: return@withContext null
        val model = loadModel(ctx, lang)
        val recognizer = Recognizer(model, 16000f)
        try {
            recognizer.acceptWaveForm(pcm, pcm.size)
            val json = JSONObject(recognizer.finalResult)
            val text = json.optString("text").takeIf { it.isNotBlank() }
            if (text != null) textCache[audioFile.absolutePath] = text
            text
        } finally {
            recognizer.close()
        }
    }

    /**
     * Декодирует AAC/m4a в 16-битный PCM, моно, 16 кГц — формат, который требует Vosk.
     * Запись в приложении делается в 44.1 кГц (возможно, несколько каналов) — сводим в моно
     * и ресэмплируем простой линейной интерполяцией (для распознавания речи этого достаточно).
     */
    private fun decodeToPcm16kMono(file: File): ByteArray? = runCatching {
        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { trackIndex = i; format = f; break }
        }
        if (trackIndex < 0 || format == null) { extractor.release(); return null }
        extractor.selectTrack(trackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val srcChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val rawPcm = ByteArrayOutputStream()
        val bufferInfo = MediaCodec.BufferInfo()
        var sawInputEOS = false
        var sawOutputEOS = false

        while (!sawOutputEOS) {
            if (!sawInputEOS) {
                val inIdx = codec.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx)!!
                    val sampleSize = extractor.readSampleData(inBuf, 0)
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        sawInputEOS = true
                    } else {
                        codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
            if (outIdx >= 0) {
                val outBuf = codec.getOutputBuffer(outIdx)!!
                val chunk = ByteArray(bufferInfo.size)
                outBuf.get(chunk)
                outBuf.clear()
                rawPcm.write(chunk)
                codec.releaseOutputBuffer(outIdx, false)
                if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) sawOutputEOS = true
            }
        }
        codec.stop(); codec.release(); extractor.release()

        val raw = rawPcm.toByteArray()
        if (raw.isEmpty()) return null
        val samples = ShortArray(raw.size / 2)
        ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)

        val mono = if (srcChannels <= 1) samples else ShortArray(samples.size / srcChannels) { i ->
            var sum = 0
            for (c in 0 until srcChannels) sum += samples[i * srcChannels + c]
            (sum / srcChannels).toShort()
        }

        val targetRate = 16000
        val resampled = if (srcRate == targetRate) mono else {
            val ratio = srcRate.toDouble() / targetRate
            val outLen = (mono.size / ratio).toInt()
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
    }.getOrNull()
}
