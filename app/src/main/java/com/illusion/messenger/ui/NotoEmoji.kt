package com.illusion.messenger.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Объёмные смайлики Noto (© Google, CC BY 4.0, https://googlefonts.github.io/noto-emoji-animation/).
 *  • Статичные картинки 96×96 лежат в приложении (assets/emoji) — работают без интернета, одинаково на любом телефоне.
 *  • Анимированные (WebP 512×512, ~370 КБ) скачиваются с fonts.gstatic.com только когда нужны —
 *    для крупных смайликов в сообщениях — и хранятся в кэше (до 60 МБ).
 *  • Свои анимированные «Иллюзия» (20 штук) — в assets/emoji_own, без интернета; заменяют Noto, если включены.
 *  • Сам смайлик в сообщении передаётся обычным символом Юникода: старые версии и другие клиенты его поймут.
 */
object NotoEmoji {
    class E(val emoji: String, val cp: String, val anim: String?)

    val ALL: List<E> = listOf(
        E("😀", "1f600", "1f600"),
        E("😃", "1f603", "1f603"),
        E("😄", "1f604", "1f604"),
        E("😁", "1f601", "1f601"),
        E("😆", "1f606", "1f606"),
        E("😅", "1f605", "1f605"),
        E("😂", "1f602", "1f602"),
        E("🤣", "1f923", "1f923"),
        E("😊", "1f60a", "1f60a"),
        E("😇", "1f607", "1f607"),
        E("🙂", "1f642", "1f642"),
        E("🙃", "1f643", "1f643"),
        E("😉", "1f609", "1f609"),
        E("😌", "1f60c", "1f60c"),
        E("😍", "1f60d", "1f60d"),
        E("🥰", "1f970", "1f970"),
        E("😘", "1f618", "1f618"),
        E("😗", "1f617", "1f617"),
        E("😙", "1f619", "1f619"),
        E("😚", "1f61a", "1f61a"),
        E("😋", "1f60b", "1f60b"),
        E("😛", "1f61b", "1f61b"),
        E("😝", "1f61d", "1f61d"),
        E("😜", "1f61c", "1f61c"),
        E("🤪", "1f92a", "1f92a"),
        E("🤨", "1f928", "1f928"),
        E("🧐", "1f9d0", "1f9d0"),
        E("🤓", "1f913", "1f913"),
        E("😎", "1f60e", "1f60e"),
        E("🥳", "1f973", "1f973"),
        E("😏", "1f60f", "1f60f"),
        E("😒", "1f612", "1f612"),
        E("😞", "1f61e", "1f61e"),
        E("😔", "1f614", "1f614"),
        E("😟", "1f61f", "1f61f"),
        E("😕", "1f615", "1f615"),
        E("🙁", "1f641", "1f641"),
        E("😣", "1f623", "1f623"),
        E("😖", "1f616", "1f616"),
        E("😫", "1f62b", "1f62b"),
        E("😩", "1f629", "1f629"),
        E("🥺", "1f97a", "1f97a"),
        E("😢", "1f622", "1f622"),
        E("😭", "1f62d", "1f62d"),
        E("😤", "1f624", "1f624"),
        E("😠", "1f620", "1f620"),
        E("😡", "1f621", "1f621"),
        E("🤬", "1f92c", "1f92c"),
        E("🤯", "1f92f", "1f92f"),
        E("😳", "1f633", "1f633"),
        E("🥵", "1f975", "1f975"),
        E("🥶", "1f976", "1f976"),
        E("😱", "1f631", "1f631"),
        E("😨", "1f628", "1f628"),
        E("😰", "1f630", "1f630"),
        E("😥", "1f625", "1f625"),
        E("😓", "1f613", "1f613"),
        E("🤗", "1f917", "1f917"),
        E("🤔", "1f914", "1f914"),
        E("🤭", "1f92d", "1f92d"),
        E("🤫", "1f92b", "1f92b"),
        E("🤥", "1f925", "1f925"),
        E("😶", "1f636", "1f636"),
        E("😐", "1f610", "1f610"),
        E("😑", "1f611", "1f611"),
        E("😬", "1f62c", "1f62c"),
        E("🙄", "1f644", "1f644"),
        E("😯", "1f62f", "1f62f"),
        E("😦", "1f626", "1f626"),
        E("😧", "1f627", "1f627"),
        E("😮", "1f62e", "1f62e"),
        E("😲", "1f632", "1f632"),
        E("🥱", "1f971", "1f971"),
        E("😴", "1f634", "1f634"),
        E("🤤", "1f924", "1f924"),
        E("😪", "1f62a", "1f62a"),
        E("😵", "1f635", "1f635"),
        E("🤐", "1f910", "1f910"),
        E("🥴", "1f974", "1f974"),
        E("🤢", "1f922", "1f922"),
        E("🤮", "1f92e", "1f92e"),
        E("🤧", "1f927", "1f927"),
        E("😷", "1f637", "1f637"),
        E("🤒", "1f912", "1f912"),
        E("🤕", "1f915", "1f915"),
        E("🤑", "1f911", "1f911"),
        E("🤠", "1f920", "1f920"),
        E("😈", "1f608", "1f608"),
        E("👿", "1f47f", "1f47f"),
        E("👻", "1f47b", "1f47b"),
        E("💀", "1f480", "1f480"),
        E("👽", "1f47d", "1f47d"),
        E("🤖", "1f916", "1f916"),
        E("🎃", "1f383", null),
        E("😺", "1f63a", "1f63a"),
        E("😸", "1f638", "1f638"),
        E("😹", "1f639", "1f639"),
        E("😻", "1f63b", "1f63b"),
        E("😼", "1f63c", "1f63c"),
        E("😽", "1f63d", "1f63d"),
        E("🙀", "1f640", "1f640"),
        E("😿", "1f63f", "1f63f"),
        E("😾", "1f63e", "1f63e"),
        E("👋", "1f44b", "1f44b"),
        E("🤚", "1f91a", "1f91a"),
        E("✋", "270b", "270b"),
        E("👌", "1f44c", "1f44c"),
        E("🤌", "1f90c", "1f90c"),
        E("✌️", "270c_fe0f", "270c_fe0f"),
        E("🤞", "1f91e", "1f91e"),
        E("🤟", "1f91f", "1f91f"),
        E("🤘", "1f918", "1f918"),
        E("🤙", "1f919", "1f919"),
        E("👈", "1f448", "1f448"),
        E("👉", "1f449", "1f449"),
        E("👆", "1f446", "1f446"),
        E("👇", "1f447", "1f447"),
        E("👍", "1f44d", "1f44d"),
        E("👎", "1f44e", "1f44e"),
        E("✊", "270a", "270a"),
        E("👊", "1f44a", "1f44a"),
        E("👏", "1f44f", "1f44f"),
        E("🙌", "1f64c", "1f64c"),
        E("🙏", "1f64f", "1f64f"),
        E("💪", "1f4aa", "1f4aa"),
        E("❤️", "2764_fe0f", "2764_fe0f"),
        E("🧡", "1f9e1", "1f9e1"),
        E("💛", "1f49b", "1f49b"),
        E("💚", "1f49a", "1f49a"),
        E("💙", "1f499", "1f499"),
        E("💜", "1f49c", "1f49c"),
        E("🖤", "1f5a4", "1f5a4"),
        E("🤍", "1f90d", "1f90d"),
        E("💔", "1f494", "1f494"),
        E("💕", "1f495", "1f495"),
        E("💯", "1f4af", "1f4af"),
        E("🔥", "1f525", "1f525"),
        E("✨", "2728", "2728"),
        E("⭐", "2b50", "2b50"),
        E("🌈", "1f308", "1f308"),
        E("☀️", "2600_fe0f", null),
        E("🌙", "1f319", null),
        E("⚡", "26a1", "26a1"),
        E("🎉", "1f389", "1f389"),
        E("🎁", "1f381", "1f381"),
        E("🎈", "1f388", "1f388"),
        E("🍕", "1f355", "1f355"),
        E("🍔", "1f354", "1f354"),
        E("🍟", "1f35f", null),
        E("☕", "2615", "2615"),
        E("🍺", "1f37a", null),
        E("🍷", "1f377", "1f377"),
        E("🐶", "1f436", null),
        E("🐱", "1f431", null),
        E("🦊", "1f98a", "1f98a"),
        E("🐻", "1f43b", "1f43b"),
        E("🐼", "1f43c", "1f43c"),
        E("🐸", "1f438", "1f438"),
        E("🦄", "1f984", "1f984"),
        E("🌹", "1f339", "1f339"),
        E("🌸", "1f338", "1f338"),
        E("🍀", "1f340", "1f340"),
        E("🚀", "1f680", "1f680"),
        E("💎", "1f48e", "1f48e"),
        E("🎵", "1f3b5", null),
        E("📷", "1f4f7", "1f4f7"),
        E("💡", "1f4a1", "1f4a1"),
        E("✅", "2705", "2705"),
        E("❌", "274c", "274c"),
        E("❓", "2753", "2753")
    )

    /** Символ → смайлик. Включены варианты без U+FE0F («❤» и «❤️» — одно и то же). */
    val byText: Map<String, E> = HashMap<String, E>().apply {
        ALL.forEach { e -> put(e.emoji, e); put(e.emoji.replace("\uFE0F", ""), e) }
    }

    /** Ищем сначала длинные последовательности, чтобы «❤️» не распался на «❤» + FE0F. */
    val REGEX: Regex = Regex(byText.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) })

    /**
     * Свой анимированный набор «Иллюзия»: нарисован для приложения, лежит в assets/emoji_own
     * (статичный s_<код>.webp и анимация <код>.webp). Работает без интернета. Порядок — как во вкладке панели.
     */
    private val OWN_ORDER: List<String> = listOf("1f600", "1f602", "1f60d", "1f970", "1f60e", "1f914", "1f62d", "1f631", "1f973", "1f618", "1f97a", "1f609", "1f60a", "1f622", "1f621", "1f634", "1f47b", "2764_fe0f", "1f525", "2b50")
    private val OWN: Set<String> = OWN_ORDER.toSet()
    val ownList: List<E> by lazy { OWN_ORDER.mapNotNull { cp -> ALL.firstOrNull { it.cp == cp } } }
    fun hasOwn(cp: String) = cp in OWN

    // ---------------- Настройки ----------------
    private lateinit var appCtx: Context
    private val volumetricState = mutableStateOf(true)
    private val animatedState = mutableStateOf(true)
    private val ownState = mutableStateOf(true)

    /** Смайлики «Иллюзия» вместо Noto там, где они есть. */
    var own: Boolean
        get() = ownState.value
        set(v) { ownState.value = v; prefs().edit().putBoolean("own_emoji", v).apply() }

    fun isOwn(cp: String, force: Boolean = false) = cp in OWN && (force || own)

    /** Объёмные смайлики вместо смайликов системного шрифта. */
    var volumetric: Boolean
        get() = volumetricState.value
        set(v) { volumetricState.value = v; prefs().edit().putBoolean("noto_on", v).apply() }

    /** Анимированные крупные смайлики (загружаются с серверов Google). */
    var animated: Boolean
        get() = animatedState.value
        set(v) { animatedState.value = v; prefs().edit().putBoolean("noto_anim", v).apply() }

    private fun prefs() = appCtx.getSharedPreferences("illusion", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        volumetricState.value = prefs().getBoolean("noto_on", true)
        animatedState.value = prefs().getBoolean("noto_anim", true)
        ownState.value = prefs().getBoolean("own_emoji", true)
        dir = File(appCtx.filesDir, "emoji_anim").apply { mkdirs() }
    }

    // ---------------- Статичные ----------------
    private val bitmaps = LruCache<String, ImageBitmap>(256)

    fun static(cp: String, forceOwn: Boolean = false): ImageBitmap? {
        val mine = isOwn(cp, forceOwn)
        val key = if (mine) "o:$cp" else cp
        bitmaps.get(key)?.let { return it }
        val path = if (mine) "emoji_own/s_$cp.webp" else "emoji/$cp.webp"
        return runCatching {
            appCtx.assets.open(path).use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
        }.getOrNull()?.also { bitmaps.put(key, it) }
    }

    /** Источник анимации своего смайлика (из приложения, без сети). */
    @RequiresApi(28)
    fun ownSource(cp: String): ImageDecoder.Source = ImageDecoder.createSource(appCtx.assets, "emoji_own/$cp.webp")

    // ---------------- Анимированные ----------------
    private const val CACHE_LIMIT = 60L * 1024 * 1024
    private lateinit var dir: File
    internal val main = Handler(Looper.getMainLooper())
    private val cacheLock = Any()
    private val io = Executors.newFixedThreadPool(2)
    private val loading: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val failedAt = ConcurrentHashMap<String, Long>()
    /** Состояние Compose: файл скачан → экраны с этим смайликом перерисуются сами. */
    val ready = mutableStateMapOf<String, Boolean>()

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    private fun file(cp: String) = File(dir, "$cp.webp")

    /** Готовый файл анимации или null (тогда загрузка запускается в фоне). */
    fun animFile(e: E): File? {
        val cp = e.anim ?: return null
        val f = file(cp)
        if (f.exists() && f.length() > 0) return f
        val last = failedAt[cp]
        if (last != null && SystemClock.elapsedRealtime() - last < 5 * 60_000) return null   // не долбим сеть
        if (loading.add(cp)) io.execute { download(cp) }
        return null
    }

    private fun download(cp: String) {
        try {
            val req = Request.Builder().url("https://fonts.gstatic.com/s/e/notoemoji/latest/$cp/512.webp").build()
            http.newCall(req).execute().use { r ->
                val body = r.body
                if (!r.isSuccessful || body == null) throw java.io.IOException("HTTP ${r.code}")
                val tmp = File(dir, "$cp.tmp")
                body.byteStream().use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                if (tmp.length() < 1000 || !tmp.renameTo(file(cp))) { tmp.delete(); throw java.io.IOException("bad file") }
            }
            failedAt.remove(cp)
            prune()
            main.post { ready[cp] = true }
        } catch (e: Exception) {
            failedAt[cp] = SystemClock.elapsedRealtime()
        } finally {
            loading.remove(cp)
        }
    }

    /** Повреждённый файл: удаляем, чтобы скачать заново. */
    fun drop(cp: String) {
        synchronized(cacheLock) { runCatching { file(cp).delete() } }
        main.post { ready.remove(cp) }
    }

    private fun prune() {
        synchronized(cacheLock) {
            val files = dir.listFiles()?.filter { it.name.endsWith(".webp") } ?: return
            var total = files.sumOf { it.length() }
            if (total <= CACHE_LIMIT) return
            files.sortedBy { it.lastModified() }.forEach { f ->
                if (total <= CACHE_LIMIT * 3 / 4) return
                total -= f.length()
                runCatching { f.delete() }
            }
        }
    }

    fun cacheBytes(): Long = synchronized(cacheLock) { dir.listFiles()?.sumOf { it.length() } ?: 0L }
    fun clearCache() {
        synchronized(cacheLock) { dir.listFiles()?.forEach { runCatching { it.delete() } } }
        if (Looper.myLooper() == Looper.getMainLooper()) ready.clear() else main.post { ready.clear() }
    }

    /** Сообщение состоит только из 1–3 смайликов (наших или своих :code:) — показываем крупно, без «пузыря». */
    fun bigEmojiTokens(text: String, customCodes: Set<String>): List<String>? {
        if (!volumetric) return null
        val t = text.trim()
        if (t.isEmpty() || t.length > 64) return null
        val tokens = mutableListOf<String>()
        var i = 0
        val custom = com.illusion.messenger.p2p.P2PNode.EMOJI_RE
        while (i < t.length) {
            if (t[i].isWhitespace()) { i++; continue }
            val c = custom.matchAt(t, i)
            if (c != null && c.groupValues[1] in customCodes) { tokens += c.value; i = c.range.last + 1; continue }
            val n = REGEX.matchAt(t, i) ?: return null
            tokens += n.value; i = n.range.last + 1
            if (i < t.length && t[i] == '\uFE0F') i++
        }
        return tokens.takeIf { it.size in 1..3 }
    }
}

/** Статичный объёмный смайлик; если картинки нет — обычный символ. */
@Composable
fun NotoStatic(e: NotoEmoji.E, size: Dp, modifier: Modifier = Modifier, forceOwn: Boolean = false) {
    val mine = NotoEmoji.isOwn(e.cp, forceOwn)
    val img = remember(e.cp, mine) { NotoEmoji.static(e.cp, forceOwn) }
    if (img != null) Image(img, e.emoji, modifier.size(size))
    else Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Text(e.emoji, fontSize = with(LocalDensity.current) { (size * 0.8f).toSp() })
    }
}

/**
 * Крупный смайлик с анимацией (Android 9+):
 *  • свой «Иллюзия» — сразу, из приложения;
 *  • Noto — когда скачается, а до этого статичный.
 */
@Composable
fun NotoAnimated(e: NotoEmoji.E, size: Dp, modifier: Modifier = Modifier, forceOwn: Boolean = false) {
    if (!NotoEmoji.animated || Build.VERSION.SDK_INT < 28) { NotoStatic(e, size, modifier, forceOwn); return }
    if (NotoEmoji.isOwn(e.cp, forceOwn)) {
        AnimatedSource(e, "own:" + e.cp, size, modifier, forceOwn, onFail = {}) { NotoEmoji.ownSource(e.cp) }
        return
    }
    val anim = e.anim ?: run { NotoStatic(e, size, modifier); return }
    NotoEmoji.ready[anim]            // подписка на «скачалось»
    val f = NotoEmoji.animFile(e)
    if (f == null) NotoStatic(e, size, modifier)
    else AnimatedSource(e, f.absolutePath, size, modifier, false, onFail = { NotoEmoji.drop(anim) }) { ImageDecoder.createSource(f) }
}

@RequiresApi(28)
@Composable
private fun AnimatedSource(
    e: NotoEmoji.E, key: String, size: Dp, modifier: Modifier, forceOwn: Boolean,
    onFail: () -> Unit, source: () -> ImageDecoder.Source
) {
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceIn(16, 512)
    val drawable by produceState<Drawable?>(null, key, px) {
        value = withContext(Dispatchers.IO) {
            try {
                ImageDecoder.decodeDrawable(source()) { d, _, _ ->
                    d.setTargetSize(px, px)
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onFail()
                null
            } catch (_: Throwable) {
                null
            }
        }
    }
    val d = drawable
    if (d == null) { NotoStatic(e, size, modifier, forceOwn); return }
    var tick by remember(d) { mutableIntStateOf(0) }
    // Drawable держит колбэк слабой ссылкой — храним его здесь, пока смайлик на экране
    val cb = remember(d) {
        object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { tick++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) { NotoEmoji.main.postAtTime(what, `when`) }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) { NotoEmoji.main.removeCallbacks(what) }
        }
    }
    DisposableEffect(d) {
        d.callback = cb
        d.setBounds(0, 0, px, px)
        (d as? AnimatedImageDrawable)?.start()
        onDispose { (d as? AnimatedImageDrawable)?.stop(); d.callback = null }
    }
    Canvas(modifier.size(size)) {
        if (tick < 0) return@Canvas          // чтение состояния → перерисовка на каждом кадре
        drawIntoCanvas { c ->
            val k = this.size.width / px
            c.nativeCanvas.save(); c.nativeCanvas.scale(k, k); d.draw(c.nativeCanvas); c.nativeCanvas.restore()
        }
    }
}
