package com.illusion.messenger.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.illusion.messenger.theme.IllusionTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Предпросмотр ссылки (как в Telegram) — заголовок, описание и картинка сайта,
 * извлечённые из его Open Graph / обычных meta-тегов. Загружается на устройстве
 * получателя при показе сообщения (никаких изменений в сетевом протоколе не нужно) и
 * кешируется в памяти, чтобы повторный показ того же сообщения не делал новый запрос.
 */
object LinkPreview {

    data class Meta(val url: String, val title: String?, val description: String?, val imageUrl: String?, val siteName: String?)
    private class Slot<T>(val v: T?)

    // URL -> распарсенные метаданные (Slot(null) — попытка была, ConcurrentHashMap null не допускает)
    private val metaCache = ConcurrentHashMap<String, Slot<Meta>>()
    // URL картинки -> уже загруженный уменьшенный битмап
    private val imgCache = LruCache<String, Slot<Bitmap>>(48)

    private val urlRegex = Regex("""https?://[^\s<>"]+""")

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
    }

    /** Первая ссылка в тексте сообщения, если есть. */
    fun firstUrl(text: String): String? = urlRegex.find(text)?.value?.trimEnd('.', ',', ')', '>', '"', '\'')

    private fun metaTag(html: String, prop: String): String? {
        // ищем <meta property="og:xxx" content="..."> в любом порядке атрибутов, без внешней библиотеки парсинга HTML
        val patterns = listOf(
            Regex("""<meta[^>]+(?:property|name)=["']$prop["'][^>]+content=["']([^"']*)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]+content=["']([^"']*)["'][^>]+(?:property|name)=["']$prop["']""", RegexOption.IGNORE_CASE)
        )
        for (p in patterns) p.find(html)?.groupValues?.get(1)?.let { if (it.isNotBlank()) return decodeHtmlEntities(it) }
        return null
    }

    private fun decodeHtmlEntities(s: String): String = s
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">")

    private fun absoluteUrl(base: String, maybeRelative: String): String = runCatching {
        if (maybeRelative.startsWith("http://") || maybeRelative.startsWith("https://")) maybeRelative
        else java.net.URL(java.net.URL(base), maybeRelative).toString()
    }.getOrDefault(maybeRelative)

    private suspend fun fetchMeta(url: String): Meta? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(url)
                .header("User-Agent", "Mozilla/5.0 (Android) IllusionMessenger/LinkPreview")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val ct = resp.header("Content-Type") ?: ""
                if (!ct.contains("html", ignoreCase = true)) return@use null
                // ограничиваем объём, чтобы не тянуть огромные страницы целиком — метатеги всегда в <head>
                val body = resp.body?.byteStream()?.bufferedReader()?.use { it.readText(200_000) } ?: return@use null
                val title = metaTag(body, "og:title") ?: Regex("<title[^>]*>([^<]*)</title>", RegexOption.IGNORE_CASE)
                    .find(body)?.groupValues?.get(1)?.let { decodeHtmlEntities(it.trim()) }
                val desc = metaTag(body, "og:description") ?: metaTag(body, "description")
                val img = metaTag(body, "og:image")?.let { absoluteUrl(url, it) }
                val site = metaTag(body, "og:site_name") ?: runCatching { java.net.URL(url).host }.getOrNull()
                if (title == null && img == null) null else Meta(url, title, desc, img, site)
            }
        }.getOrNull()
    }

    private fun Reader.readText(maxChars: Int): String {
        val sb = StringBuilder()
        val buf = CharArray(8192)
        while (sb.length < maxChars) {
            val need = minOf(buf.size, maxChars - sb.length)
            val n = this.read(buf, 0, need)
            if (n <= 0) break
            sb.append(buf, 0, n)
        }
        return sb.toString()
    }

    private suspend fun fetchImage(url: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url).build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val stream = resp.body?.byteStream() ?: return@use null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16384)
                var total = 0L
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > 4L * 1024 * 1024) return@use null
                    out.write(buf, 0, n)
                }
                val bytes = out.toByteArray()
                if (bytes.isEmpty()) return@use null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@use null
                var sample = 1
                while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun load(url: String): Meta? {
        metaCache[url]?.let { return it.v }
        val res = fetchMeta(url)
        metaCache[url] = Slot(res)
        return res
    }

    suspend fun loadImage(url: String): Bitmap? {
        imgCache.get(url)?.let { return it.v }
        val res = fetchImage(url)
        imgCache.put(url, Slot(res))
        return res
    }
}

private typealias Reader = java.io.BufferedReader

/** Карточка превью ссылки под текстом сообщения: картинка (если есть) + заголовок + описание + домен. */
@Composable
fun LinkPreviewCard(url: String, t: IllusionTheme, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val meta by produceState<LinkPreview.Meta?>(initialValue = null, url) { value = LinkPreview.load(url) }
    val m = meta ?: return
    if (m.title == null && m.imageUrl == null) return

    val bmp by produceState<Bitmap?>(initialValue = null, m.imageUrl) {
        value = m.imageUrl?.let { LinkPreview.loadImage(it) }
    }

    Surface(
        color = Color(t.chatBg).copy(alpha = 0.6f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.widthIn(max = 280.dp).padding(top = 4.dp)
            .clickable {
                if (m.url.startsWith("http://") || m.url.startsWith("https://")) {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(m.url))) }
                }
            }
    ) {
        Column(Modifier.padding(0.dp)) {
            bmp?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 140.dp).clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)),
                    contentScale = ContentScale.Crop)
            }
            Column(Modifier.padding(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.height(0.dp))
                }
                m.siteName?.let { Text(it.uppercase(), color = Color(t.accent), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                m.title?.let { Text(it, color = Color(t.text), fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                m.description?.let { Text(it, color = Color(t.secondary), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
