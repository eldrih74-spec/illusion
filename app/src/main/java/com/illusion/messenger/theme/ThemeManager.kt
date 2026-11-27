package com.illusion.messenger.theme

import androidx.compose.material3.Shapes
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import android.content.Context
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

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
    val builtIn: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject()
        .put("format", "illusion-theme-1").put("id", id).put("name", name).put("dark", dark)
        .put("primary", hex(primary)).put("accent", hex(accent)).put("background", hex(background))
        .put("chatBg", hex(chatBg)).put("bubbleOut", hex(bubbleOut)).put("bubbleIn", hex(bubbleIn))
        .put("text", hex(text)).put("secondary", hex(secondary))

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
            text = parse(o.getString("text")), secondary = parse(o.getString("secondary"))
        )
    }
}

private fun c(v: Long) = v.toInt()

val BUILT_IN_THEMES = listOf(
    IllusionTheme("tg_day", "Telegram Day", false,
        c(0xFF517DA2), c(0xFF3390EC), c(0xFFFFFFFF), c(0xFFCFDDE8),
        c(0xFFEFFDDE), c(0xFFFFFFFF), c(0xFF000000), c(0xFF8D8E90), true),
    IllusionTheme("tg_night", "Telegram Night", true,
        c(0xFF242F3D), c(0xFF5EA5E8), c(0xFF17212B), c(0xFF0E1621),
        c(0xFF2B5278), c(0xFF182533), c(0xFFFFFFFF), c(0xFF7F91A4), true),
    IllusionTheme("illusion", "Иллюзия", true,
        c(0xFF2A1B3D), c(0xFFB388FF), c(0xFF1A1226), c(0xFF120C1C),
        c(0xFF5B3A8C), c(0xFF2A2038), c(0xFFFFFFFF), c(0xFF9C8FB0), true),
)

class ThemeManager(context: Context) {
    private val file = File(context.filesDir, "themes.json")
    private val prefs = context.getSharedPreferences("illusion_theme", Context.MODE_PRIVATE)
    val themes = mutableStateListOf<IllusionTheme>().apply { addAll(BUILT_IN_THEMES) }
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
        wallpaper?.let { File(dir, it).delete() }
        val n = "wallpaper_${System.currentTimeMillis()}.jpg"
        File(dir, n).writeBytes(bytes)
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
    fun themeFor(chatId: String): IllusionTheme =
        chatLooks[chatId]?.themeId?.let { id -> themes.firstOrNull { it.id == id } } ?: current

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
        look(chatId).wallpaper?.let { File(dir, it).delete() }
        val n = "chatwp_${chatId.hashCode().toUInt()}_${System.currentTimeMillis()}.jpg"
        File(dir, n).writeBytes(bytes)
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

    init { load(); loadLooks() }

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
        runCatching { file.writeText(a.toString()) }
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val a = JSONArray(file.readText())
            for (i in 0 until a.length()) themes.add(IllusionTheme.fromJson(a.getJSONObject(i)))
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
    CompositionLocalProvider(LocalAppTheme provides t) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(14.dp),   // поля ввода, выпадающие меню
                small = RoundedCornerShape(16.dp),
                medium = RoundedCornerShape(20.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(28.dp)    // диалоги
            ),
            content = content
        )
    }
}
