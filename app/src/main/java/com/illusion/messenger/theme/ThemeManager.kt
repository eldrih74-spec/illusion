package com.illusion.messenger.theme

import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.illusion.messenger.data.Avatars
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Варианты анимации заголовка «Иллюзия» в режиме ожидания на главном экране. */
enum class TitleIdleAnim(val key: String) {
    SHIMMER("shimmer"),
    WAVE("wave"),
    BREATH("breath"),
    GHOST("ghost"),
    AURORA("aurora"),
    NONE("none");

    companion object {
        fun fromKey(k: String?): TitleIdleAnim = entries.firstOrNull { it.key == k } ?: SHIMMER
    }
}

/** Тема «Иллюзии». Цвета — ARGB Int. Экспортируется в JSON, можно делиться с друзьями. */
data class IllusionTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val primary: Int,     // шапка
    val accent: Int,      // кнопки, ссылки, бейджи
    val background: Int,  // фон экранов
    val chatBg: Int,      // фон переписки
    val bubbleOut: Int,   // мои сообщения
    val bubbleIn: Int,    // входящие
    val text: Int,
    val secondary: Int,
    val builtIn: Boolean = false,
    val icon: String? = null   // эмодзи-значок темы в списке (необязательно)
) {
    fun toJson(): JSONObject = JSONObject()
        .put("format", "illusion-theme-1").put("id", id).put("name", name).put("dark", dark)
        .put("primary", hex(primary)).put("accent", hex(accent)).put("background", hex(background))
        .put("chatBg", hex(chatBg)).put("bubbleOut", hex(bubbleOut)).put("bubbleIn", hex(bubbleIn))
        .put("text", hex(text)).put("secondary", hex(secondary)).put("icon", icon ?: "")

    companion object {
        fun hex(c: Int) = String.format("#%08X", c)
        private fun parse(s: String) = android.graphics.Color.parseColor(s)
        fun fromJson(o: JSONObject, newId: String? = null) = IllusionTheme(
            id = newId ?: o.optString("id", UUID.randomUUID().toString()),
            name = o.optString("name", "Theme"),
            dark = o.optBoolean("dark", false),
            primary = parse(o.getString("primary")), accent = parse(o.getString("accent")),
            background = parse(o.getString("background")), chatBg = parse(o.getString("chatBg")),
            bubbleOut = parse(o.getString("bubbleOut")), bubbleIn = parse(o.getString("bubbleIn")),
            text = parse(o.getString("text")), secondary = parse(o.getString("secondary")),
            icon = o.optString("icon").ifEmpty { null }
        )
    }
}

/**
 * Второй цвет градиента, автоматически получаемый из акцента темы сдвигом оттенка
 * (без изменения модели темы/JSON — работает для любой темы, встроенной или своей).
 * Используется для лёгких градиентных акцентов (кнопка «Новый чат», кольцо аватара,
 * счётчик непрочитанных) — более «флагманский» вид без необходимости задавать второй цвет вручную.
 */
fun IllusionTheme.accentGradientEnd(): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent, hsv)
    hsv[0] = (hsv[0] - 42f + 360f) % 360f
    hsv[2] = (hsv[2] * 0.92f).coerceIn(0f, 1f)
    return android.graphics.Color.HSVToColor(android.graphics.Color.alpha(accent), hsv)
}
fun IllusionTheme.accentBrush(): Brush = Brush.linearGradient(listOf(Color(accent), Color(accentGradientEnd())))

/**
 * Второй цвет лёгкого градиента для ЛЮБОГО базового цвета (не только акцента) — тот же
 * сдвиг оттенка/яркости, что и accentGradientEnd(), но без привязки к конкретному полю темы.
 * Используется для градиента исходящих пузырей сообщений (на основе bubbleOut), чтобы
 * пузырь выглядел «флагманским» в любой теме, включая пользовательские.
 */
private fun shiftedGradientEnd(base: Int): Int {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(base, hsv)
    hsv[0] = (hsv[0] - 30f + 360f) % 360f
    hsv[2] = (hsv[2] * 0.90f).coerceIn(0f, 1f)
    return android.graphics.Color.HSVToColor(android.graphics.Color.alpha(base), hsv)
}
fun IllusionTheme.bubbleOutBrush(): Brush = Brush.linearGradient(listOf(Color(bubbleOut), Color(shiftedGradientEnd(bubbleOut))))

private fun c(v: Long) = v.toInt()

val BUILT_IN_THEMES = listOf(
    IllusionTheme("tg_day", "Telegram Day", false,
        c(0xFF517DA2), c(0xFF3390EC), c(0xFFFFFFFF), c(0xFFCFDDE8),
        c(0xFFEFFDDE), c(0xFFFFFFFF), c(0xFF000000), c(0xFF8D8E90), true, icon = "\ud83c\udf1e"),
    IllusionTheme("tg_night", "Telegram Night", true,
        c(0xFF242F3D), c(0xFF5EA5E8), c(0xFF17212B), c(0xFF0E1621),
        c(0xFF2B5278), c(0xFF182533), c(0xFFFFFFFF), c(0xFF7F91A4), true, icon = "\ud83c\udf19"),
    IllusionTheme("illusion", "Иллюзия", true,
        c(0xFF2A1B3D), c(0xFFB388FF), c(0xFF1A1226), c(0xFF120C1C),
        c(0xFF5B3A8C), c(0xFF2A2038), c(0xFFFFFFFF), c(0xFF9C8FB0), true, icon = "\u2728"),
    IllusionTheme("illusion_aurora", "Illusion Aurora", true,
        c(0xFF0A0C0E), c(0xFF2FE6C8), c(0xFF050607), c(0xFF0B0D10),
        c(0xFF123B35), c(0xFF15181C), c(0xFFFFFFFF), c(0xFF8A9199), true, icon = "\ud83c\udf0c"),
)

/** Значки для узорчатого фона профиля (тайлинг по шапке). */
val PROFILE_BG_ICONS = listOf("\u2764\ufe0f", "\u2b50", "\ud83d\udd25", "\ud83c\udf1f", "\ud83d\udc8e", "\ud83c\udf40", "\u2728", "\ud83c\udf19", "\ud83c\udf38", "\ud83d\udc51", "\ud83c\udf0a", "\u26a1")

class ThemeManager(context: Context) {
    private val file = File(context.filesDir, "themes.json")
    private val prefs = context.getSharedPreferences("illusion_theme", Context.MODE_PRIVATE)
    val themes = mutableStateListOf<IllusionTheme>().apply { addAll(BUILT_IN_THEMES); addAll(SeasonalThemes.all.map { it.theme }) }
    var currentId by mutableStateOf(prefs.getString("current", "tg_day") ?: "tg_day")
        private set
    val current: IllusionTheme get() = themes.firstOrNull { it.id == currentId } ?: themes.first()

    // ---------- Обои чата ----------
    private val dir = context.filesDir
    var wallpaper by mutableStateOf(prefs.getString("wallpaper", null)?.takeIf { File(dir, it).exists() })
        private set
    var wallpaperDim by mutableFloatStateOf(prefs.getFloat("wp_dim", 0.15f))
        private set
    fun wallpaperFile(): File? = wallpaper?.let { File(dir, it) }
    fun setWallpaper(bytes: ByteArray) {
        val n = "wallpaper_${System.currentTimeMillis()}.jpg"
        runCatching { File(dir, n).writeBytes(bytes) }.onFailure { return }
        wallpaper?.let { File(dir, it).delete() }
        wallpaper = n
        prefs.edit().putString("wallpaper", n).apply()
    }
    fun removeWallpaper() {
        wallpaper?.let { File(dir, it).delete() }
        wallpaper = null
        prefs.edit().remove("wallpaper").apply()
    }
    fun setDim(v: Float) { wallpaperDim = v; prefs.edit().putFloat("wp_dim", v).apply() }

    // ---------- Оформление отдельных чатов ----------
    /**
     * Своё оформление чата. themeId == null — тема как во всём приложении.
     * wallpaper == null и noWallpaper == false — обои как во всём приложении.
     */
    data class ChatLook(
        val themeId: String? = null,
        val wallpaper: String? = null,
        val dim: Float = 0.15f,
        val noWallpaper: Boolean = false
    ) {
        val isDefault get() = themeId == null && wallpaper == null && !noWallpaper
    }

    val chatLooks = mutableStateMapOf<String, ChatLook>()

    fun look(chatId: String): ChatLook = chatLooks[chatId] ?: ChatLook()

    /** Тема чата: своя, если выбрана и ещё существует, иначе общая. */
    // ---------- Динамический акцент (Material You-подобный) ----------
    /** Подбирать ли акцентный цвет чата по фото собеседника/группы вместо фиксированной темы. */
    var dynamicAccentEnabled by mutableStateOf(prefs.getBoolean("dyn_accent", true))
        private set
    fun updateDynamicAccentEnabled(v: Boolean) { dynamicAccentEnabled = v; prefs.edit().putBoolean("dyn_accent", v).apply() }
    private val dynamicAccentCache = mutableMapOf<String, Int?>()
    /** Акцентный цвет, усреднённый и насыщенный из фото чата — null, если фото нет или функция
     *  выключена. Кэшируется в памяти по id (сбрасывается при смене чата, не переживает перезапуск). */
    fun dynamicAccent(chatId: String): Int? {
        if (!dynamicAccentEnabled) return null
        dynamicAccentCache[chatId]?.let { return it }
        val f = Avatars.file(chatId)
        val color = if (!f.exists()) null else runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 16 }
            val bmp = BitmapFactory.decodeFile(f.absolutePath, opts) ?: return@runCatching null
            var r = 0L; var g = 0L; var b = 0L; var n = 0L
            var y = 0
            while (y < bmp.height) {
                var x = 0
                while (x < bmp.width) {
                    val p = bmp.getPixel(x, y)
                    r += android.graphics.Color.red(p); g += android.graphics.Color.green(p); b += android.graphics.Color.blue(p); n++
                    x += 2
                }
                y += 2
            }
            if (n == 0L) return@runCatching null
            val avg = android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(avg, hsv)
            // усреднённый цвет фото часто слишком блёклый/тёмный для акцента — усиливаем
            hsv[1] = hsv[1].coerceAtLeast(0.55f)
            hsv[2] = hsv[2].coerceIn(0.45f, 0.82f)
            android.graphics.Color.HSVToColor(255, hsv)
        }.getOrNull()
        dynamicAccentCache[chatId] = color
        return color
    }
    fun invalidateDynamicAccent(chatId: String) { dynamicAccentCache.remove(chatId) }

    fun themeFor(chatId: String): IllusionTheme {
        val explicitId = chatLooks[chatId]?.themeId
        val base = explicitId?.let { id -> themes.firstOrNull { it.id == id } } ?: current
        // Если пользователь явно выбрал тему для этого чата — не подменяем её акцент.
        if (explicitId != null) return base
        val dyn = dynamicAccent(chatId) ?: return base
        return base.copy(accent = dyn)
    }

    fun wallpaperFor(chatId: String): File? {
        val l = chatLooks[chatId]
        if (l?.noWallpaper == true) return null
        l?.wallpaper?.let { n -> File(dir, n).takeIf { it.exists() }?.let { return it } }
        return wallpaperFile()
    }

    fun dimFor(chatId: String): Float = chatLooks[chatId]?.takeIf { it.wallpaper != null }?.dim ?: wallpaperDim

    private fun updateLook(chatId: String, f: (ChatLook) -> ChatLook) {
        val n = f(look(chatId))
        if (n.isDefault) chatLooks.remove(chatId) else chatLooks[chatId] = n
        persistLooks()
    }

    fun setChatTheme(chatId: String, themeId: String?) = updateLook(chatId) { it.copy(themeId = themeId) }

    fun setChatWallpaper(chatId: String, bytes: ByteArray) {
        val n = "chatwp_${chatId.hashCode().toUInt()}_${System.currentTimeMillis()}.jpg"
        runCatching { File(dir, n).writeBytes(bytes) }.onFailure { return }
        look(chatId).wallpaper?.let { File(dir, it).delete() }
        updateLook(chatId) { it.copy(wallpaper = n, noWallpaper = false) }
    }

    /** none = true — в чате без обоев; false — обои как во всём приложении. */
    fun clearChatWallpaper(chatId: String, none: Boolean) {
        look(chatId).wallpaper?.let { File(dir, it).delete() }
        updateLook(chatId) { it.copy(wallpaper = null, noWallpaper = none) }
    }

    fun setChatDim(chatId: String, v: Float) = updateLook(chatId) { it.copy(dim = v) }

    fun resetChat(chatId: String) {
        look(chatId).wallpaper?.let { File(dir, it).delete() }
        chatLooks.remove(chatId); persistLooks()
    }

    private fun persistLooks() {
        val o = JSONObject()
        chatLooks.forEach { (id, l) ->
            o.put(id, JSONObject().put("theme", l.themeId ?: "").put("wp", l.wallpaper ?: "")
                .put("dim", l.dim.toDouble()).put("none", l.noWallpaper))
        }
        prefs.edit().putString("chat_looks", o.toString()).apply()
    }

    private fun loadLooks() {
        runCatching {
            val o = JSONObject(prefs.getString("chat_looks", null) ?: return)
            o.keys().forEach { id ->
                runCatching {
                    val j = o.getJSONObject(id)
                    chatLooks[id] = ChatLook(
                        themeId = j.optString("theme").ifEmpty { null },
                        wallpaper = j.optString("wp").ifEmpty { null }?.takeIf { File(dir, it).exists() },
                        dim = j.optDouble("dim", 0.15).toFloat(),
                        noWallpaper = j.optBoolean("none", false)
                    )
                }
            }
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val ioLock = Any()

    private fun ui(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    private fun decodeBitmap(f: File, maxDim: Int): ImageBitmap? {
        if (!f.exists() || f.length() <= 0L) return null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while (w / sample > maxDim || h / sample > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(f.absolutePath, opts)?.asImageBitmap()
        } catch (_: Throwable) {
            null
        }
    }

    private fun hasValidImageBounds(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            opts.outWidth in 1..8192 && opts.outHeight in 1..8192
        } catch (_: Throwable) {
            false
        }
    }

    // ---------- Значок рядом с именем ----------
    /** Значок рядом с именем: эмодзи ИЛИ своя маленькая картинка. Храним на id — свой профиль (store.myId), собеседник или группа. Видно только у вас в приложении. */
    data class NameBadge(val emoji: String? = null, val image: String? = null) {
        val isEmpty get() = emoji == null && image == null
    }
    private val badgeDir = File(dir, "badges").apply { mkdirs() }
    val badges = mutableStateMapOf<String, NameBadge>()
    /** Растёт при каждом изменении значка данного id — как Avatars.version, заставляет картинку перечитаться без remember(). */
    val badgeVersion = mutableStateMapOf<String, Int>()
    private val badgeImageCache = LruCache<String, ImageBitmap>(32)
    private val badgeSnap = ConcurrentHashMap<String, NameBadge>()

    private fun safeId(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_").take(60)
    private fun bumpBadge(id: String) { badgeVersion[id] = (badgeVersion[id] ?: 0) + 1 }

    fun badgeFor(id: String): NameBadge = badges[id]?.takeIf { !it.isEmpty } ?: peerBadges[id] ?: NameBadge()

    /** Картинка значка. Вызывать внутри композиции: чтение badgeVersion[id] подписывает экран на изменения — так же, как Avatars.image(). */
    fun badgeImage(id: String): ImageBitmap? {
        val local = badges[id]?.takeIf { !it.isEmpty }
        if (local == null) return peerBadgeImage(id)
        val v = badgeVersion[id] ?: 0
        val key = "$id:$v"
        badgeImageCache.get(key)?.let { return it }
        val name = local.image ?: return null
        val img = decodeBitmap(File(badgeDir, name), 256) ?: return null
        badgeImageCache.put(key, img)
        return img
    }

    fun setBadgeEmoji(id: String, emoji: String) {
        val oldImg = synchronized(ioLock) {
            val prev = badgeSnap[id]?.image
            val b = NameBadge(emoji = emoji)
            badgeSnap[id] = b
            persistBadgesLocked()
            prev
        }
        oldImg?.let { runCatching { File(badgeDir, it).delete() } }
        ui {
            badges[id] = NameBadge(emoji = emoji)
            bumpBadge(id)
        }
    }

    fun setBadgeImage(id: String, bytes: ByteArray) {
        if (!hasValidImageBounds(bytes)) return
        val n = "badge_${safeId(id)}_${System.currentTimeMillis()}.png"
        val outFile = File(badgeDir, n)
        if (runCatching { outFile.writeBytes(bytes) }.isFailure) return
        val oldImg = synchronized(ioLock) {
            val prev = badgeSnap[id]?.image
            badgeSnap[id] = NameBadge(image = n)
            persistBadgesLocked()
            prev
        }
        oldImg?.let { runCatching { File(badgeDir, it).delete() } }
        ui {
            badges[id] = NameBadge(image = n)
            bumpBadge(id)
        }
    }

    fun clearBadge(id: String) {
        val oldImg = synchronized(ioLock) {
            val prev = badgeSnap.remove(id)?.image
            persistBadgesLocked()
            prev
        }
        oldImg?.let { runCatching { File(badgeDir, it).delete() } }
        ui {
            badges.remove(id)
            bumpBadge(id)
        }
    }

    private fun persistBadgesLocked() {
        val o = JSONObject()
        badgeSnap.forEach { (id, b) -> o.put(id, JSONObject().put("emoji", b.emoji ?: "").put("image", b.image ?: "")) }
        prefs.edit().putString("badges", o.toString()).apply()
    }

    private fun loadBadges() {
        runCatching {
            val o = JSONObject(prefs.getString("badges", null) ?: return)
            o.keys().forEach { id ->
                runCatching {
                    val j = o.getJSONObject(id)
                    val emoji = j.optString("emoji").ifEmpty { null }
                    val image = j.optString("image").ifEmpty { null }?.takeIf { File(badgeDir, it).exists() }
                    if (emoji != null || image != null) {
                        val b = NameBadge(emoji, image)
                        badges[id] = b
                        badgeSnap[id] = b
                    }
                }
            }
        }
    }

    // ---------- Значок собеседника: тот, что он сам транслирует со своего устройства ----------
    /** Получено по сети от собеседника. Если вы сами назначили значок этому id через
     *  редактор (badges[id]), он показывается вместо этого — личный выбор важнее. */
    private val peerBadgeDir = File(dir, "peer_badges").apply { mkdirs() }
    val peerBadges = mutableStateMapOf<String, NameBadge>()
    val peerBadgeVersion = mutableStateMapOf<String, Int>()
    private val peerBadgeImageCache = LruCache<String, ImageBitmap>(32)
    private val peerBadgeSnap = ConcurrentHashMap<String, NameBadge>()
    private fun bumpPeerBadge(id: String) { peerBadgeVersion[id] = (peerBadgeVersion[id] ?: 0) + 1 }

    private fun sha256Of(text: String?, bytes: ByteArray?): String {
        if (text == null && bytes == null) return ""
        val md = MessageDigest.getInstance("SHA-256")
        text?.let { md.update(it.toByteArray()) }
        bytes?.let { md.update(it) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Хэш собственного значка id — чтобы сообщить собеседникам, менялся он или нет. */
    fun badgeHash(id: String): String {
        val b = badgeSnap[id]?.takeIf { !it.isEmpty } ?: return ""
        val bytes = b.image?.let { runCatching { File(badgeDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull() }
        return sha256Of(b.emoji, bytes)
    }
    /** Байты картинки своего значка id — для отправки собеседникам. */
    fun badgeImageBytes(id: String): ByteArray? =
        badgeSnap[id]?.image?.let { runCatching { File(badgeDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull() }
    fun myBadgeSnapshot(id: String): NameBadge? = badgeSnap[id]

    private fun peerBadgeHash(id: String): String {
        val b = peerBadgeSnap[id]?.takeIf { !it.isEmpty } ?: return ""
        val bytes = b.image?.let { runCatching { File(peerBadgeDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull() }
        return sha256Of(b.emoji, bytes)
    }
    /** true — хэш, полученный от собеседника, отличается от уже сохранённого, пора запросить данные. */
    fun peerBadgeNeedsUpdate(id: String, remoteHash: String): Boolean = remoteHash != peerBadgeHash(id)

    /** Значок, который собеседник сам выбрал себе — напрямую, без учёта вашей личной настройки для него.
     *  null — собеседник ничего не транслировал (не настроил, либо вы ещё не подключались после того, как он это сделал). */
    fun peerBadgeOnly(id: String): NameBadge? = peerBadges[id]?.takeIf { !it.isEmpty }
    /** Картинка этого значка собеседника (если это картинка, а не эмодзи). */
    fun peerBadgeImageOnly(id: String): ImageBitmap? = peerBadgeImage(id)

    private fun peerBadgeImage(id: String): ImageBitmap? {
        val v = peerBadgeVersion[id] ?: 0
        val key = "$id:$v"
        peerBadgeImageCache.get(key)?.let { return it }
        val name = peerBadges[id]?.image ?: return null
        val img = decodeBitmap(File(peerBadgeDir, name), 256) ?: return null
        peerBadgeImageCache.put(key, img)
        return img
    }

    /** Применить значок, полученный по сети от собеседника id. null/null — собеседник его убрал. */
    fun receivePeerBadge(id: String, emoji: String?, imageBytes: ByteArray?) {
        if (id.isBlank()) return
        val safeEmoji = emoji?.take(16)?.ifEmpty { null }
        val next: NameBadge? = when {
            safeEmoji == null && imageBytes == null -> null
            imageBytes != null -> {
                if (imageBytes.size > 2_000_000 || !hasValidImageBounds(imageBytes)) return
                val n = "pbadge_${safeId(id)}_${System.currentTimeMillis()}.png"
                if (runCatching { File(peerBadgeDir, n).writeBytes(imageBytes) }.isFailure) return
                NameBadge(image = n)
            }
            else -> NameBadge(emoji = safeEmoji)
        }
        val oldImg = synchronized(ioLock) {
            val prev = peerBadgeSnap[id]?.image
            if (next == null) peerBadgeSnap.remove(id) else peerBadgeSnap[id] = next
            persistPeerBadgesLocked()
            prev
        }
        if (oldImg != null && oldImg != next?.image) {
            runCatching { File(peerBadgeDir, oldImg).delete() }
        }
        ui {
            if (next == null) peerBadges.remove(id) else peerBadges[id] = next
            bumpPeerBadge(id)
        }
    }

    private fun persistPeerBadgesLocked() {
        val o = JSONObject()
        peerBadgeSnap.forEach { (id, b) -> o.put(id, JSONObject().put("emoji", b.emoji ?: "").put("image", b.image ?: "")) }
        prefs.edit().putString("peer_badges", o.toString()).apply()
    }

    private fun loadPeerBadges() {
        runCatching {
            val o = JSONObject(prefs.getString("peer_badges", null) ?: return)
            o.keys().forEach { id ->
                runCatching {
                    val j = o.getJSONObject(id)
                    val emoji = j.optString("emoji").ifEmpty { null }
                    val image = j.optString("image").ifEmpty { null }?.takeIf { File(peerBadgeDir, it).exists() }
                    if (emoji != null || image != null) {
                        val b = NameBadge(emoji, image)
                        peerBadges[id] = b
                        peerBadgeSnap[id] = b
                    }
                }
            }
        }
    }

    // ---------- Фон профиля ----------
    /** Фон шапки профиля вместо сплошного цвета: узор из значка, своя картинка или своё видео (зацикленное, без звука). Видно только у вас в приложении. */
    /** fx/fy (-1..1) — какая часть картинки/видео видна в шапке (как BiasAlignment): 0/0 — центр. */
    data class ProfileBg(val mode: String = "default", val icon: String? = null, val image: String? = null, val video: String? = null,
                         val fx: Float = 0f, val fy: Float = 0f) {
        val isDefault get() = mode == "default"
    }
    private fun clampBias(v: Float) = if (v.isNaN()) 0f else v.coerceIn(-1f, 1f)
    /** Добавка к хэшу фона только при сдвинутом положении — у несдвинутых фонов хэш прежний (совместимо со старыми версиями). */
    private fun posTag(b: ProfileBg) = if (b.fx == 0f && b.fy == 0f) "" else ":" + String.format(java.util.Locale.US, "%.3f,%.3f", b.fx, b.fy)
    /** Сдвинуть видимую часть своей картинки/видео фона профиля, чтобы нужный кусок не обрезался. */
    fun setProfileBgPosition(id: String, fx: Float, fy: Float) {
        val next = synchronized(ioLock) {
            val cur = profileBgSnap[id] ?: return
            if (cur.mode != "image" && cur.mode != "video") return
            val n = cur.copy(fx = clampBias(fx), fy = clampBias(fy))
            profileBgSnap[id] = n
            persistProfileBgsLocked()
            n
        }
        ui {
            profileBgs[id] = next
            bumpProfileBg(id)
        }
    }
    private val bgDir = File(dir, "profile_bg").apply { mkdirs() }
    val profileBgs = mutableStateMapOf<String, ProfileBg>()
    /** Растёт при каждом изменении фона данного id — как Avatars.version, заставляет картинку перечитаться без remember(). */
    val profileBgVersion = mutableStateMapOf<String, Int>()
    private val profileBgImageCache = LruCache<String, ImageBitmap>(16)
    private val profileBgSnap = ConcurrentHashMap<String, ProfileBg>()

    private fun bumpProfileBg(id: String) { profileBgVersion[id] = (profileBgVersion[id] ?: 0) + 1 }

    fun profileBgFor(id: String): ProfileBg = profileBgs[id]?.takeIf { !it.isDefault } ?: peerProfileBgs[id] ?: ProfileBg()
    fun profileBgVideoFile(id: String): File? {
        val local = profileBgs[id]?.takeIf { !it.isDefault }
        if (local != null) return local.video?.let { File(bgDir, it) }?.takeIf { it.exists() }
        return peerProfileBgs[id]?.video?.let { File(peerBgDir, it) }?.takeIf { it.exists() }
    }

    /** Картинка фона профиля. Вызывать внутри композиции: чтение profileBgVersion[id] подписывает экран на изменения. */
    fun profileBgImage(id: String): ImageBitmap? {
        val local = profileBgs[id]?.takeIf { !it.isDefault }
        if (local == null) return peerProfileBgImage(id)
        val v = profileBgVersion[id] ?: 0
        val key = "$id:$v"
        profileBgImageCache.get(key)?.let { return it }
        val name = local.image ?: return null
        val img = decodeBitmap(File(bgDir, name), 1080) ?: return null
        profileBgImageCache.put(key, img)
        return img
    }

    private fun deleteBgFiles(dirFile: File, bg: ProfileBg?) {
        if (bg == null) return
        bg.image?.let { runCatching { File(dirFile, it).delete() } }
        bg.video?.let { runCatching { File(dirFile, it).delete() } }
    }

    fun setProfileBgIcon(id: String, icon: String) {
        val next = ProfileBg(mode = "icons", icon = icon)
        val prev = synchronized(ioLock) {
            val old = profileBgSnap.put(id, next)
            persistProfileBgsLocked()
            old
        }
        deleteBgFiles(bgDir, prev)
        ui {
            profileBgs[id] = next
            bumpProfileBg(id)
        }
    }

    fun setProfileBgImage(id: String, bytes: ByteArray) {
        if (!hasValidImageBounds(bytes)) return
        val n = "pbgimg_${safeId(id)}_${System.currentTimeMillis()}.jpg"
        if (runCatching { File(bgDir, n).writeBytes(bytes) }.isFailure) return
        val next = ProfileBg(mode = "image", image = n)
        val prev = synchronized(ioLock) {
            val old = profileBgSnap.put(id, next)
            persistProfileBgsLocked()
            old
        }
        deleteBgFiles(bgDir, prev)
        ui {
            profileBgs[id] = next
            bumpProfileBg(id)
        }
    }

    fun setProfileBgVideo(id: String, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val n = "pbgvid_${safeId(id)}_${System.currentTimeMillis()}.mp4"
        if (runCatching { File(bgDir, n).writeBytes(bytes) }.isFailure) return
        val next = ProfileBg(mode = "video", video = n)
        val prev = synchronized(ioLock) {
            val old = profileBgSnap.put(id, next)
            persistProfileBgsLocked()
            old
        }
        deleteBgFiles(bgDir, prev)
        ui {
            profileBgs[id] = next
            bumpProfileBg(id)
        }
    }

    fun clearProfileBg(id: String) {
        val prev = synchronized(ioLock) {
            val old = profileBgSnap.remove(id)
            persistProfileBgsLocked()
            old
        }
        deleteBgFiles(bgDir, prev)
        ui {
            profileBgs.remove(id)
            bumpProfileBg(id)
        }
    }

    private fun persistProfileBgsLocked() {
        val o = JSONObject()
        profileBgSnap.forEach { (id, b) ->
            o.put(id, JSONObject().put("mode", b.mode).put("icon", b.icon ?: "").put("image", b.image ?: "").put("video", b.video ?: "")
                .put("fx", b.fx.toDouble()).put("fy", b.fy.toDouble()))
        }
        prefs.edit().putString("profile_bgs", o.toString()).apply()
    }

    private fun loadProfileBgs() {
        runCatching {
            val o = JSONObject(prefs.getString("profile_bgs", null) ?: return)
            o.keys().forEach { id ->
                runCatching {
                    val j = o.getJSONObject(id)
                    val mode = j.optString("mode", "default")
                    val icon = j.optString("icon").ifEmpty { null }
                    val image = j.optString("image").ifEmpty { null }?.takeIf { File(bgDir, it).exists() }
                    val video = j.optString("video").ifEmpty { null }?.takeIf { File(bgDir, it).exists() }
                    if (mode in setOf("icons", "image", "video")) {
                        val b = ProfileBg(mode, icon, image, video,
                            clampBias(j.optDouble("fx", 0.0).toFloat()), clampBias(j.optDouble("fy", 0.0).toFloat()))
                        profileBgs[id] = b
                        profileBgSnap[id] = b
                    }
                }
            }
        }
    }

    // ---------- Фон профиля собеседника: тот, что он сам транслирует со своего устройства ----------
    private val peerBgDir = File(dir, "peer_profile_bg").apply { mkdirs() }
    val peerProfileBgs = mutableStateMapOf<String, ProfileBg>()
    val peerProfileBgVersion = mutableStateMapOf<String, Int>()
    private val peerProfileBgImageCache = LruCache<String, ImageBitmap>(16)
    private val peerProfileBgSnap = ConcurrentHashMap<String, ProfileBg>()
    private fun bumpPeerProfileBg(id: String) { peerProfileBgVersion[id] = (peerProfileBgVersion[id] ?: 0) + 1 }

    /** Хэш собственного фона профиля id — чтобы сообщить собеседникам, менялся он или нет. */
    fun profileBgHash(id: String): String {
        val b = profileBgSnap[id]?.takeIf { !it.isDefault } ?: return ""
        val bytes = when (b.mode) {
            "image" -> b.image?.let { runCatching { File(bgDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull() }
            "video" -> b.video?.let { runCatching { File(bgDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull() }
            else -> null
        }
        return sha256Of(b.mode + ":" + (b.icon ?: "") + posTag(b), bytes)
    }
    /** Байты картинки/видео своего фона профиля id — для отправки собеседникам. */
    fun myProfileBgSnapshot(id: String): ProfileBg? = profileBgSnap[id]
    fun profileBgImageBytes(id: String): ByteArray? =
        profileBgSnap[id]?.takeIf { it.mode == "image" }?.image?.let {
            runCatching { File(bgDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull()
        }
    fun profileBgVideoBytes(id: String): ByteArray? =
        profileBgSnap[id]?.takeIf { it.mode == "video" }?.video?.let {
            runCatching { File(bgDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull()
        }

    private fun peerProfileBgHash(id: String): String {
        val b = peerProfileBgSnap[id]?.takeIf { !it.isDefault } ?: return ""
        val bytes = when (b.mode) {
            "image" -> b.image?.let { runCatching { File(peerBgDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull() }
            "video" -> b.video?.let { runCatching { File(peerBgDir, it).takeIf { f -> f.exists() }?.readBytes() }.getOrNull() }
            else -> null
        }
        return sha256Of(b.mode + ":" + (b.icon ?: "") + posTag(b), bytes)
    }
    /** true — хэш, полученный от собеседника, отличается от уже сохранённого, пора запросить данные. */
    fun peerProfileBgNeedsUpdate(id: String, remoteHash: String): Boolean = remoteHash != peerProfileBgHash(id)

    /** Фон профиля, который собеседник сам выбрал себе — напрямую, без учёта вашей личной настройки для него.
     *  null — собеседник ничего не транслировал (не настроил, либо вы ещё не подключались после того, как он это сделал). */
    fun peerProfileBgOnly(id: String): ProfileBg? = peerProfileBgs[id]?.takeIf { !it.isDefault }
    fun peerProfileBgImageOnly(id: String): ImageBitmap? = peerProfileBgImage(id)
    fun peerProfileBgVideoFileOnly(id: String): File? =
        peerProfileBgs[id]?.video?.let { File(peerBgDir, it) }?.takeIf { it.exists() }

    private fun peerProfileBgImage(id: String): ImageBitmap? {
        val v = peerProfileBgVersion[id] ?: 0
        val key = "$id:$v"
        peerProfileBgImageCache.get(key)?.let { return it }
        val name = peerProfileBgs[id]?.image ?: return null
        val img = decodeBitmap(File(peerBgDir, name), 1080) ?: return null
        peerProfileBgImageCache.put(key, img)
        return img
    }

    /** Применить фон профиля, полученный по сети от собеседника id. mode="default" — собеседник его убрал. */
    fun receivePeerProfileBg(id: String, mode: String, icon: String?, imageBytes: ByteArray?, videoBytes: ByteArray?, fx: Float = 0f, fy: Float = 0f) {
        if (id.isBlank()) return
        val next0: ProfileBg? = when (mode) {
            "default" -> null
            "icons" -> ProfileBg(mode = "icons", icon = icon?.take(16)?.ifEmpty { null } ?: "✨")
            "image" -> {
                if (imageBytes == null || imageBytes.size > 6_000_000 || !hasValidImageBounds(imageBytes)) return
                val n = "ppbgimg_${safeId(id)}_${System.currentTimeMillis()}.jpg"
                if (runCatching { File(peerBgDir, n).writeBytes(imageBytes) }.isFailure) return
                ProfileBg(mode = "image", image = n)
            }
            "video" -> {
                if (videoBytes == null || videoBytes.isEmpty() || videoBytes.size > 20_000_000) return
                val n = "ppbgvid_${safeId(id)}_${System.currentTimeMillis()}.mp4"
                if (runCatching { File(peerBgDir, n).writeBytes(videoBytes) }.isFailure) return
                ProfileBg(mode = "video", video = n)
            }
            else -> return
        }
        val next = next0?.let { if (it.mode == "image" || it.mode == "video") it.copy(fx = clampBias(fx), fy = clampBias(fy)) else it }
        val prev = synchronized(ioLock) {
            val old = if (next == null) peerProfileBgSnap.remove(id) else peerProfileBgSnap.put(id, next)
            persistPeerProfileBgsLocked()
            old
        }
        deleteBgFiles(peerBgDir, prev)
        ui {
            if (next == null) peerProfileBgs.remove(id) else peerProfileBgs[id] = next
            bumpPeerProfileBg(id)
        }
    }

    private fun persistPeerProfileBgsLocked() {
        val o = JSONObject()
        peerProfileBgSnap.forEach { (id, b) ->
            o.put(id, JSONObject().put("mode", b.mode).put("icon", b.icon ?: "").put("image", b.image ?: "").put("video", b.video ?: "")
                .put("fx", b.fx.toDouble()).put("fy", b.fy.toDouble()))
        }
        prefs.edit().putString("peer_profile_bgs", o.toString()).apply()
    }

    private fun loadPeerProfileBgs() {
        runCatching {
            val o = JSONObject(prefs.getString("peer_profile_bgs", null) ?: return)
            o.keys().forEach { id ->
                runCatching {
                    val j = o.getJSONObject(id)
                    val mode = j.optString("mode", "default")
                    val icon = j.optString("icon").ifEmpty { null }
                    val image = j.optString("image").ifEmpty { null }?.takeIf { File(peerBgDir, it).exists() }
                    val video = j.optString("video").ifEmpty { null }?.takeIf { File(peerBgDir, it).exists() }
                    if (mode in setOf("icons", "image", "video")) {
                        val b = ProfileBg(mode, icon, image, video,
                            clampBias(j.optDouble("fx", 0.0).toFloat()), clampBias(j.optDouble("fy", 0.0).toFloat()))
                        peerProfileBgs[id] = b
                        peerProfileBgSnap[id] = b
                    }
                }
            }
        }
    }

    // ---------- Значки галочек доставки ----------
    /** Один символ для «отправлено» (✓), повторяется дважды для «доставлено/прочитано». «Ждёт отправки» — свой значок. */
    var checkIcon by mutableStateOf(prefs.getString("check_icon", null) ?: "✓")
        private set
    var pendingIcon by mutableStateOf(prefs.getString("pending_icon", null) ?: "🕓")
        private set

    // Названы не setCheckIcon/setPendingIcon: такое имя совпало бы на уровне JVM с автоматическим сеттером
    // свойства checkIcon/pendingIcon (даже private) и компилятор отказался бы собирать класс ("Platform declaration clash").
    fun updateCheckIcon(v: String) { checkIcon = v; prefs.edit().putString("check_icon", v).apply() }
    fun updatePendingIcon(v: String) { pendingIcon = v; prefs.edit().putString("pending_icon", v).apply() }
    fun resetCheckIcons() {
        checkIcon = "✓"; pendingIcon = "🕓"
        prefs.edit().remove("check_icon").remove("pending_icon").apply()
    }

    // ---------- Анимация заголовка «Иллюзия» в режиме ожидания ----------
    var titleIdleAnim by mutableStateOf(
        TitleIdleAnim.fromKey(prefs.getString("title_idle_anim", null))
    )
        private set

    fun updateTitleIdleAnim(v: TitleIdleAnim) {
        titleIdleAnim = v
        prefs.edit().putString("title_idle_anim", v.key).apply()
    }

    // ---------- Сезонные темы: автоматическое включение/возврат по дате ----------
    /** Конфигурация анимации активной сейчас темы (null — текущая тема не сезонная). */
    fun activeSeasonalConfig(): SeasonalTheme? = SeasonalThemes.all.firstOrNull { it.theme.id == currentId }

    /**
     * Проверяет, наступил ли сезон одной из праздничных тем, и переключает на неё автоматически;
     * когда сезон заканчивается — возвращает ту тему, что была выбрана до него.
     * Вызывается при каждом запуске приложения (достаточно для ежедневной проверки).
     */
    private fun checkSeasonalAutoSwitch() {
        val active = SeasonalThemes.activeToday()
        val activeSavedId = prefs.getString("seasonal_active", null)
        if (active != null) {
            if (activeSavedId != active.theme.id) {
                if (activeSavedId == null) prefs.edit().putString("theme_before_seasonal", currentId).apply()
                prefs.edit().putString("seasonal_active", active.theme.id).apply()
                select(active.theme.id)
            }
        } else if (activeSavedId != null) {
            val before = prefs.getString("theme_before_seasonal", "tg_night") ?: "tg_night"
            prefs.edit().remove("seasonal_active").remove("theme_before_seasonal").apply()
            select(before)
        }
    }

    init { load(); loadLooks(); loadBadges(); loadProfileBgs(); loadPeerBadges(); loadPeerProfileBgs(); checkSeasonalAutoSwitch() }

    fun select(id: String) { currentId = id; prefs.edit().putString("current", id).apply() }

    fun save(t: IllusionTheme) {
        val i = themes.indexOfFirst { it.id == t.id }
        if (i >= 0) themes[i] = t else themes.add(t)
        persist()
    }

    fun delete(id: String) {
        if (themes.firstOrNull { it.id == id }?.builtIn != false) return
        themes.removeAll { it.id == id }
        if (currentId == id) select("tg_day")
        persist()
    }

    fun export(t: IllusionTheme): String = t.toJson().toString(2)

    fun import(json: String): IllusionTheme? = runCatching {
        IllusionTheme.fromJson(JSONObject(json.trim()), UUID.randomUUID().toString())
    }.getOrNull()?.also { save(it) }

    private fun persist() {
        val a = JSONArray()
        themes.filter { !it.builtIn }.forEach { a.put(it.toJson()) }
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(a.toString())
            if (!tmp.renameTo(file)) file.writeText(a.toString())
        }
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val a = JSONArray(file.readText())
            for (i in 0 until a.length()) {
                runCatching {
                    val t = IllusionTheme.fromJson(a.getJSONObject(i))
                    if (themes.none { it.id == t.id }) themes.add(t)
                }
            }
        }
    }
}

val LocalAppTheme = staticCompositionLocalOf { BUILT_IN_THEMES[0] }

@Composable
fun IllusionMaterialTheme(t: IllusionTheme, content: @Composable () -> Unit) {
    val base = if (t.dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = Color(t.accent), onPrimary = Color.White,
        secondary = Color(t.accent), onSecondary = Color.White,
        background = Color(t.background), onBackground = Color(t.text),
        surface = Color(t.background), onSurface = Color(t.text),
        surfaceVariant = Color(t.bubbleIn), onSurfaceVariant = Color(t.secondary),
        surfaceContainerHigh = Color(t.background), surfaceContainerHighest = Color(t.bubbleIn)
    )
    val typography = Typography(
        headlineMedium = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
        titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.15.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.15.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.2.sp),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp),
        labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp)
    )
    CompositionLocalProvider(LocalAppTheme provides t) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(16.dp),   // поля ввода, выпадающие меню
                small = RoundedCornerShape(18.dp),
                medium = RoundedCornerShape(20.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(28.dp)    // диалоги
            ),
            content = content
        )
    }
}
