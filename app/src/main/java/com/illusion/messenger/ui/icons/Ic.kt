package com.illusion.messenger.ui.icons

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap

/** Шесть стилей собственного набора значков «Иллюзии». */
enum class IconStyle(val key: String) { LINE("line"), BOLD("bold"), DUOTONE("duo"), GLASS("glass"), NEON("neon"), BUBBLE("bubble") }

/**
 * Собственные значки «Иллюзии»: 59 штук, нарисованы на сетке 24×24.
 * Каждый значок — набор частей: L — линия, S — фигура (в стилях «Дуотон» и «Стекло» заливается), D — точка (всегда залита).
 * Цвет задаёт Icon(tint = …): значки чёрные с прозрачностью, tint перекрашивает их целиком.
 * Стиль хранится в состоянии Compose — при смене все экраны перерисовываются сами.
 */
object Ic {
    private class P(val d: String, val kind: Char)

    private lateinit var appCtx: Context
    private val styleState = mutableStateOf(IconStyle.LINE)
    var style: IconStyle
        get() = styleState.value
        set(v) {
            styleState.value = v
            if (::appCtx.isInitialized)
                appCtx.getSharedPreferences("illusion", Context.MODE_PRIVATE).edit().putString("icon_style", v.key).apply()
        }

    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        val k = appCtx.getSharedPreferences("illusion", Context.MODE_PRIVATE).getString("icon_style", null)
        styleState.value = IconStyle.entries.firstOrNull { it.key == k } ?: IconStyle.LINE
    }

    private val cache = ConcurrentHashMap<String, ImageVector>()

    /** Значок в текущем стиле. emphasized — «акцентный»: фигуры слегка залиты (выбранная вкладка, кнопки действий). */
    fun get(name: String, emphasized: Boolean = false): ImageVector = of(name, styleState.value, emphasized)

    /** Значок в заданном стиле (для превью в окне выбора стиля). */
    fun of(name: String, st: IconStyle, emphasized: Boolean = false): ImageVector =
        cache.getOrPut("$name|${st.key}|$emphasized") { build(name, st, emphasized) }

    private val MIRROR = setOf("ArrowBack", "Backspace", "ExitToApp", "InsertDriveFile", "Reply", "Send", "Undo", "VolumeUp")

    private fun build(name: String, st: IconStyle, emph: Boolean): ImageVector {
        val parts = DATA[name] ?: DATA.getValue("Close")
        val ink = SolidColor(Color.Black)
        val sw = when (st) { IconStyle.LINE -> 1.6f; IconStyle.BOLD -> 2.3f; IconStyle.DUOTONE -> 1.8f
            IconStyle.GLASS -> 1.6f; IconStyle.NEON -> 1.6f; IconStyle.BUBBLE -> 2.3f }
        var fillA = if (st == IconStyle.DUOTONE) 0.28f else 0f
        if (emph && st != IconStyle.GLASS) fillA = maxOf(fillA, 0.35f)
        val glassFill = Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black.copy(alpha = 0.1f), startY = 3f, endY = 21f)

        val b = ImageVector.Builder(name = "ic_$name", defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f, autoMirror = name in MIRROR)
        if (st == IconStyle.BUBBLE) {
            b.addPath(addPathNodes("M12 0a12 12 0 1 1 0 24a12 12 0 1 1 0-24z"), fill = ink, fillAlpha = 0.14f)
            b.addGroup(scaleX = 0.72f, scaleY = 0.72f, pivotX = 12f, pivotY = 12f)
        }
        if (st == IconStyle.NEON) parts.filter { it.kind != 'D' }.forEach { p ->
            // мягкое свечение под линией
            b.addPath(addPathNodes(p.d), stroke = ink, strokeAlpha = 0.22f, strokeLineWidth = 4.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
        parts.forEach { p ->
            val nodes = addPathNodes(p.d)
            when (p.kind) {
                'D' -> b.addPath(nodes, pathFillType = PathFillType.EvenOdd, fill = ink)
                'S' -> b.addPath(nodes, pathFillType = PathFillType.EvenOdd,
                    fill = when { st == IconStyle.GLASS -> glassFill; fillA > 0f -> ink; else -> null },
                    fillAlpha = if (st == IconStyle.GLASS) 1f else fillA,
                    stroke = ink, strokeLineWidth = sw, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
                else -> b.addPath(nodes, stroke = ink, strokeLineWidth = sw,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
            }
        }
        if (st == IconStyle.BUBBLE) b.clearGroup()
        return b.build()
    }

    // ---------------- Значки по именам (совпадают с прежними именами Material) ----------------
    val AccountCircle: ImageVector get() = get("AccountCircle")
    val Add: ImageVector get() = get("Add")
    val ArrowBack: ImageVector get() = get("ArrowBack")
    val AttachFile: ImageVector get() = get("AttachFile")
    val Backspace: ImageVector get() = get("Backspace")
    val Backup: ImageVector get() = get("Backup")
    val BatteryAlert: ImageVector get() = get("BatteryAlert")
    val Bluetooth: ImageVector get() = get("Bluetooth")
    val Call: ImageVector get() = get("Call", emphasized = true)
    val CallEnd: ImageVector get() = get("CallEnd", emphasized = true)
    val Cameraswitch: ImageVector get() = get("Cameraswitch")
    val ChatBubble: ImageVector get() = get("ChatBubble")
    val ChatBubbleOutline: ImageVector get() = get("ChatBubbleOutline")
    val Check: ImageVector get() = get("Check")
    val Close: ImageVector get() = get("Close")
    val Collections: ImageVector get() = get("Collections")
    val ContentCopy: ImageVector get() = get("ContentCopy")
    val ContentPaste: ImageVector get() = get("ContentPaste")
    val Delete: ImageVector get() = get("Delete")
    val Edit: ImageVector get() = get("Edit")
    val Folder: ImageVector get() = get("Folder")
    val Menu: ImageVector get() = get("Menu")
    val EmojiEmotions: ImageVector get() = get("EmojiEmotions")
    val ExitToApp: ImageVector get() = get("ExitToApp")
    val Gif: ImageVector get() = get("Gif")
    val Group: ImageVector get() = get("Group")
    val Groups: ImageVector get() = get("Groups")
    val Image: ImageVector get() = get("Image")
    val InsertDriveFile: ImageVector get() = get("InsertDriveFile")
    val Keyboard: ImageVector get() = get("Keyboard")
    val Language: ImageVector get() = get("Language")
    val Lock: ImageVector get() = get("Lock")
    val Mic: ImageVector get() = get("Mic")
    val MicOff: ImageVector get() = get("MicOff")
    val MoreVert: ImageVector get() = get("MoreVert")
    val Movie: ImageVector get() = get("Movie")
    val MusicNote: ImageVector get() = get("MusicNote")
    val Notifications: ImageVector get() = get("Notifications")
    val Info: ImageVector get() = get("Info")
    val Pin: ImageVector get() = get("Pin")
    val PinOff: ImageVector get() = get("PinOff")
    val Forward: ImageVector get() = get("Forward")
    val ChevronRight: ImageVector get() = get("ChevronRight")
    val NotificationsOff: ImageVector get() = get("NotificationsOff")
    val Palette: ImageVector get() = get("Palette")
    val Password: ImageVector get() = get("Password")
    val Pause: ImageVector get() = get("Pause", emphasized = true)
    val People: ImageVector get() = get("People")
    val Person: ImageVector get() = get("Person")
    val PersonAdd: ImageVector get() = get("PersonAdd")
    val PersonRemove: ImageVector get() = get("PersonRemove")
    val Photo: ImageVector get() = get("Photo")
    val PhotoCamera: ImageVector get() = get("PhotoCamera")
    val PlayArrow: ImageVector get() = get("PlayArrow", emphasized = true)
    val Public: ImageVector get() = get("Public")
    val Reply: ImageVector get() = get("Reply")
    val Restore: ImageVector get() = get("Restore")
    val Search: ImageVector get() = get("Search")
    val Send: ImageVector get() = get("Send", emphasized = true)
    val Settings: ImageVector get() = get("Settings")
    val SystemUpdate: ImageVector get() = get("SystemUpdate")
    val Subtitles: ImageVector get() = get("Subtitles")
    val Star: ImageVector get() = get("Star", emphasized = true)
    val Timer: ImageVector get() = get("Timer")
    val Undo: ImageVector get() = get("Undo")
    val Videocam: ImageVector get() = get("Videocam")
    val VideocamOff: ImageVector get() = get("VideocamOff")
    val VisibilityOff: ImageVector get() = get("VisibilityOff")
    val VolumeUp: ImageVector get() = get("VolumeUp")
    val Wallpaper: ImageVector get() = get("Wallpaper")
    val Warning: ImageVector get() = get("Warning")
    val Wifi: ImageVector get() = get("Wifi")
    val WifiTethering: ImageVector get() = get("WifiTethering")

    private val DATA: Map<String, List<P>> = mapOf(
        "AccountCircle" to listOf(P("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0 -18z", 'S'), P("M12 7.25a3 3 0 1 1 0 6a3 3 0 1 1 0 -6z", 'S'), P("M6.3 18.2c1.2-1.9 3.3-3.1 5.7-3.1s4.5 1.2 5.7 3.1", 'L')),
        "Add" to listOf(P("M12 5v14M5 12h14", 'L')),
        "ArrowBack" to listOf(P("M19 12H5M11 6l-6 6 6 6", 'L')),
        "AttachFile" to listOf(P("M20 11.5l-7.8 7.8a5 5 0 0 1-7.1-7.1l8.2-8.2a3.3 3.3 0 0 1 4.7 4.7l-8.1 8.1a1.6 1.6 0 0 1-2.3-2.3l7.4-7.4", 'L')),
        "Backspace" to listOf(P("M8.5 5H19a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H8.5a1.5 1.5 0 0 1-1.1-.5L2.8 12.6a1 1 0 0 1 0-1.2l4.6-5.9A1.5 1.5 0 0 1 8.5 5z", 'S'), P("M11.5 9.5l5 5M16.5 9.5l-5 5", 'L')),
        "Backup" to listOf(P("M7 18.5a4.5 4.5 0 0 1-.6-9 6 6 0 0 1 11.6 1.5 3.75 3.75 0 0 1-.5 7.5z", 'S'), P("M12 17v-6M9.5 13.3L12 10.8l2.5 2.5", 'L')),
        "BatteryAlert" to listOf(P("M9 4.5h6a1.5 1.5 0 0 1 1.5 1.5v13a1.5 1.5 0 0 1-1.5 1.5H9A1.5 1.5 0 0 1 7.5 19V6A1.5 1.5 0 0 1 9 4.5z", 'S'), P("M10.5 2.5h3M12 8.5v5", 'L'), P("M12 15.700000000000001a1.1 1.1 0 1 1 0 2.2a1.1 1.1 0 1 1 0 -2.2z", 'D')),
        "Bluetooth" to listOf(P("M7 7.5l10 9-5 4.5V3l5 4.5-10 9", 'L')),
        "Call" to listOf(P("M6.6 3.5h2.2c.5 0 .9.3 1 .8l.8 3.3c.1.4 0 .9-.4 1.1L8.6 9.9c1.2 2.5 3.1 4.4 5.5 5.5l1.2-1.6c.3-.4.7-.5 1.1-.4l3.3.8c.5.1.8.5.8 1v2.2c0 1-.9 1.9-1.9 1.8C11.3 18.7 5.3 12.7 4.8 5.4c-.1-1 .8-1.9 1.8-1.9z", 'S')),
        "CallEnd" to listOf(P("M3 13.4c4.9-4.5 13.1-4.5 18 0 .4.4.4 1 .1 1.4l-1.4 1.8c-.3.4-.8.5-1.2.3l-2.8-1.3c-.4-.2-.6-.6-.6-1v-1.9c-2-.6-4.2-.6-6.2 0v1.9c0 .4-.2.8-.6 1l-2.8 1.3c-.4.2-.9.1-1.2-.3L2.9 14.8c-.3-.4-.3-1 .1-1.4z", 'S')),
        "Cameraswitch" to listOf(P("M4.5 7.5h3l1.6-2.2c.3-.5.8-.8 1.4-.8h3c.6 0 1.1.3 1.4.8l1.6 2.2h3a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z", 'S'), P("M9 13.5a3 3 0 0 1 5.2-2M15 13.7a3 3 0 0 1-5.2 2", 'L'), P("M14.4 9.3l-.2 2.2-2.2-.2M9.6 17.9l.2-2.2 2.2.2", 'L')),
        "ChatBubble" to listOf(P("M12 3.5c5 0 9 3.4 9 7.6s-4 7.6-9 7.6c-1 0-2-.1-2.9-.4L4.6 20.4c-.4.2-.8-.2-.7-.6l.9-3.4C3.6 15 3 13.1 3 11.1 3 6.9 7 3.5 12 3.5z", 'S')),
        "ChatBubbleOutline" to listOf(P("M12 3.5c5 0 9 3.4 9 7.6s-4 7.6-9 7.6c-1 0-2-.1-2.9-.4L4.6 20.4c-.4.2-.8-.2-.7-.6l.9-3.4C3.6 15 3 13.1 3 11.1 3 6.9 7 3.5 12 3.5z", 'S')),
        "Check" to listOf(P("M5 12.5l4.5 4.5L19 7.5", 'L')),
        "Close" to listOf(P("M6 6l12 12M18 6L6 18", 'L')),
        "Collections" to listOf(P("M7 3.5h12a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-10a2 2 0 0 1 2-2z", 'S'), P("M5.5 15l4-4a1 1 0 0 1 1.4 0l3.6 3.6 1.6-1.6a1 1 0 0 1 1.4 0l3 3", 'L'), P("M3 7.5v11a2 2 0 0 0 2 2h11", 'L')),
        "ContentCopy" to listOf(P("M8 8V5.5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-2.5", 'L'), P("M6 8.5h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z", 'S')),
        "ContentPaste" to listOf(P("M6.5 5h11a2 2 0 0 1 2 2v12.5a2 2 0 0 1-2 2h-11a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z", 'S'), P("M9.5 3h5a1 1 0 0 1 1 1v1.5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z", 'S')),
        "Delete" to listOf(P("M4 6.5h16", 'L'), P("M9 6.5V5a1.5 1.5 0 0 1 1.5-1.5h3A1.5 1.5 0 0 1 15 5v1.5", 'L'), P("M6 6.5l.9 12.6A2 2 0 0 0 8.9 21h6.2a2 2 0 0 0 2-1.9L18 6.5z", 'S'), P("M10 10.5v6M14 10.5v6", 'L')),
        "Edit" to listOf(P("M14.5 5.5l4 4L9 19l-4.8.8.8-4.8z", 'S'), P("M13 7l4 4", 'L')),
        "EmojiEmotions" to listOf(P("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0 -18z", 'S'), P("M9 8.8a1.2 1.2 0 1 1 0 2.4a1.2 1.2 0 1 1 0 -2.4z", 'D'), P("M15 8.8a1.2 1.2 0 1 1 0 2.4a1.2 1.2 0 1 1 0 -2.4z", 'D'), P("M8.5 14.5c.8 1.4 2 2.1 3.5 2.1s2.7-.7 3.5-2.1", 'L')),
        "ExitToApp" to listOf(P("M10 4H6.5a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2H10", 'L'), P("M14.5 8l4 4-4 4M18.5 12H9", 'L')),
        "Gif" to listOf(P("M5 5h14a2.5 2.5 0 0 1 2.5 2.5v9A2.5 2.5 0 0 1 19 19H5a2.5 2.5 0 0 1-2.5-2.5v-9A2.5 2.5 0 0 1 5 5z", 'S'), P("M10 10.2c-.3-.5-.9-.8-1.5-.8-1 0-1.8.8-1.8 2.6s.8 2.6 1.8 2.6c.9 0 1.6-.6 1.6-1.7H8.6M12.6 9.5v5M15 14.5v-5h2.6M15 12h2.1", 'L')),
        "Group" to listOf(P("M9 4.5a3.25 3.25 0 1 1 0 6.5a3.25 3.25 0 1 1 0 -6.5z", 'S'), P("M2.8 19.5c.4-3.2 3-5.5 6.2-5.5s5.8 2.3 6.2 5.5z", 'S'), P("M16.5 5.2a2.75 2.75 0 1 1 0 5.5", 'L'), P("M17.3 13.8c2.3.4 3.9 2.6 4.1 5.2", 'L')),
        "Groups" to listOf(P("M12 5a3 3 0 1 1 0 6a3 3 0 1 1 0 -6z", 'S'), P("M6.5 19.5c.4-3 2.7-5 5.5-5s5.1 2 5.5 5z", 'S'), P("M6.2 6.3a2.3 2.3 0 0 0 0 4.6M1.8 18c.3-2.3 1.9-3.9 4-4.2M17.8 6.3a2.3 2.3 0 0 1 0 4.6M22.2 18c-.3-2.3-1.9-3.9-4-4.2", 'L')),
        "Image" to listOf(P("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", 'S'), P("M3.5 17l5-5.2a1.2 1.2 0 0 1 1.7 0L15 16.5l2-2a1.2 1.2 0 0 1 1.7 0l2.3 2.3", 'L'), P("M15.5 7.5a1.5 1.5 0 1 1 0 3.0a1.5 1.5 0 1 1 0 -3.0z", 'S')),
        "InsertDriveFile" to listOf(P("M7 3h6.5L19 8.5V19a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", 'S'), P("M13.5 3v4a1.5 1.5 0 0 0 1.5 1.5h4", 'L')),
        "Keyboard" to listOf(P("M4 6h16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z", 'S'), P("M6.5 9a1 1 0 1 1 0 2a1 1 0 1 1 0 -2z", 'D'), P("M10 9a1 1 0 1 1 0 2a1 1 0 1 1 0 -2z", 'D'), P("M14 9a1 1 0 1 1 0 2a1 1 0 1 1 0 -2z", 'D'), P("M17.5 9a1 1 0 1 1 0 2a1 1 0 1 1 0 -2z", 'D'), P("M6.5 13a1 1 0 1 1 0 2a1 1 0 1 1 0 -2z", 'D'), P("M17.5 13a1 1 0 1 1 0 2a1 1 0 1 1 0 -2z", 'D'), P("M9.5 14h5", 'L')),
        "Language" to listOf(P("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0 -18z", 'S'), P("M12 3c-2.4 2.4-3.6 5.4-3.6 9s1.2 6.6 3.6 9c2.4-2.4 3.6-5.4 3.6-9S14.4 5.4 12 3z", 'L'), P("M3.5 9h17M3.5 15h17", 'L')),
        "Lock" to listOf(P("M8 10.5V7.5a4 4 0 0 1 8 0v3", 'L'), P("M6.5 10.5h11a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2h-11a2 2 0 0 1-2-2v-6a2 2 0 0 1 2-2z", 'S'), P("M12 14.2v2.6", 'L')),
        "Mic" to listOf(P("M12 3a3 3 0 0 1 3 3v5.5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", 'S'), P("M5.5 11a6.5 6.5 0 0 0 13 0", 'L'), P("M12 17.5V21M9 21h6", 'L')),
        "MicOff" to listOf(P("M12 3a3 3 0 0 1 3 3v5.5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z", 'S'), P("M5.5 11a6.5 6.5 0 0 0 13 0", 'L'), P("M12 17.5V21M9 21h6", 'L'), P("M4 4l16 16", 'L')),
        "MoreVert" to listOf(P("M12 4.0a1.5 1.5 0 1 1 0 3.0a1.5 1.5 0 1 1 0 -3.0z", 'D'), P("M12 10.5a1.5 1.5 0 1 1 0 3.0a1.5 1.5 0 1 1 0 -3.0z", 'D'), P("M12 17.0a1.5 1.5 0 1 1 0 3.0a1.5 1.5 0 1 1 0 -3.0z", 'D')),
        "Movie" to listOf(P("M3.5 9.5h17v9a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z", 'S'), P("M3.6 9.5l-.4-2.4a1.8 1.8 0 0 1 1.5-2.1l12.5-2.1a1.8 1.8 0 0 1 2.1 1.5l.4 2.4z", 'S'), P("M8.2 4.5l2.2 4.3M13.2 3.7l2.2 4.3", 'L')),
        "MusicNote" to listOf(P("M8 14.5a3 3 0 1 1 0 6a3 3 0 1 1 0 -6z", 'S'), P("M11 4.5l8 2v3.5l-8-2z", 'S'), P("M11 17.5V5", 'L')),
        "Forward" to listOf(P("M14 5l6 6-6 6", 'L'), P("M20 11h-9.5c-3.9 0-6.5 2.6-6.5 7.5", 'L')),
        "Pin" to listOf(P("M9 3.5h6l-.8 5.2 3.3 3.3v1.5h-11V12l3.3-3.3z", 'S'), P("M12 13.5V21", 'L')),
        "PinOff" to listOf(P("M9 3.5h6l-.8 5.2 3.3 3.3v1.5h-11V12l3.3-3.3z", 'S'), P("M12 13.5V21", 'L'), P("M4 4l16 16", 'L')),
        "Info" to listOf(P("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0-18z", 'S'), P("M12 11v5.5", 'L'), P("M12 7.6a1.2 1.2 0 1 1 0 2.4a1.2 1.2 0 1 1 0-2.4z", 'D')),
        "ChevronRight" to listOf(P("M9.5 6l6 6-6 6", 'L')),
        "Notifications" to listOf(P("M12 3.5c-3.3 0-5.8 2.6-5.8 5.8v3.4L4.6 15.5c-.4.6 0 1.5.8 1.5h13.2c.8 0 1.2-.9.8-1.5l-1.6-2.8V9.3c0-3.2-2.5-5.8-5.8-5.8z", 'S'), P("M9.8 19.5a2.4 2.4 0 0 0 4.4 0", 'L')),
        "NotificationsOff" to listOf(P("M12 3.5c-3.3 0-5.8 2.6-5.8 5.8v3.4L4.6 15.5c-.4.6 0 1.5.8 1.5h13.2c.8 0 1.2-.9.8-1.5l-1.6-2.8V9.3c0-3.2-2.5-5.8-5.8-5.8z", 'S'), P("M9.8 19.5a2.4 2.4 0 0 0 4.4 0", 'L'), P("M4 4l16 16", 'L')),
        "Palette" to listOf(P("M12 3a9 9 0 0 0 0 18c1.2 0 1.8-.9 1.8-1.8 0-.5-.2-.9-.5-1.2-.3-.3-.5-.7-.5-1.2 0-1 .8-1.8 1.8-1.8h2.1A4.3 4.3 0 0 0 21 10.7C21 6.4 17 3 12 3z", 'S'), P("M7.5 10.2a1.3 1.3 0 1 1 0 2.6a1.3 1.3 0 1 1 0 -2.6z", 'D'), P("M9.5 6.2a1.3 1.3 0 1 1 0 2.6a1.3 1.3 0 1 1 0 -2.6z", 'D'), P("M14.5 6.2a1.3 1.3 0 1 1 0 2.6a1.3 1.3 0 1 1 0 -2.6z", 'D')),
        "Password" to listOf(P("M4.5 7h15A2.5 2.5 0 0 1 22 9.5v5a2.5 2.5 0 0 1-2.5 2.5h-15A2.5 2.5 0 0 1 2 14.5v-5A2.5 2.5 0 0 1 4.5 7z", 'S'), P("M7 10.7a1.3 1.3 0 1 1 0 2.6a1.3 1.3 0 1 1 0 -2.6z", 'D'), P("M11.5 10.7a1.3 1.3 0 1 1 0 2.6a1.3 1.3 0 1 1 0 -2.6z", 'D'), P("M16 14.5h3", 'L')),
        "Pause" to listOf(P("M7 5h2.5a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", 'S'), P("M14.5 5H17a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-2.5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", 'S')),
        "People" to listOf(P("M9 4.5a3.25 3.25 0 1 1 0 6.5a3.25 3.25 0 1 1 0 -6.5z", 'S'), P("M2.8 19.5c.4-3.2 3-5.5 6.2-5.5s5.8 2.3 6.2 5.5z", 'S'), P("M16.5 5.2a2.75 2.75 0 1 1 0 5.5", 'L'), P("M17.3 13.8c2.3.4 3.9 2.6 4.1 5.2", 'L')),
        "Person" to listOf(P("M12 4a4 4 0 1 1 0 8a4 4 0 1 1 0 -8z", 'S'), P("M4.5 20.5c0-3.6 3.4-6.5 7.5-6.5s7.5 2.9 7.5 6.5z", 'S')),
        "PersonAdd" to listOf(P("M10 4.5a3.5 3.5 0 1 1 0 7.0a3.5 3.5 0 1 1 0 -7.0z", 'S'), P("M3 20c.4-3.5 3.3-6 7-6s6.6 2.5 7 6z", 'S'), P("M19 7v6M16 10h6", 'L')),
        "PersonRemove" to listOf(P("M10 4.5a3.5 3.5 0 1 1 0 7.0a3.5 3.5 0 1 1 0 -7.0z", 'S'), P("M3 20c.4-3.5 3.3-6 7-6s6.6 2.5 7 6z", 'S'), P("M16 10h6", 'L')),
        "Photo" to listOf(P("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", 'S'), P("M3.5 17l5-5.2a1.2 1.2 0 0 1 1.7 0L15 16.5l2-2a1.2 1.2 0 0 1 1.7 0l2.3 2.3", 'L'), P("M15.5 7.5a1.5 1.5 0 1 1 0 3.0a1.5 1.5 0 1 1 0 -3.0z", 'S')),
        "PhotoCamera" to listOf(P("M4.5 7.5h3l1.6-2.2c.3-.5.8-.8 1.4-.8h3c.6 0 1.1.3 1.4.8l1.6 2.2h3a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-15a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z", 'S'), P("M12 10.0a3.5 3.5 0 1 1 0 7.0a3.5 3.5 0 1 1 0 -7.0z", 'S')),
        "PlayArrow" to listOf(P("M8 5.6v12.8c0 .8.9 1.3 1.6.8l9.6-6.4a1 1 0 0 0 0-1.6L9.6 4.8C8.9 4.3 8 4.8 8 5.6z", 'S')),
        "Public" to listOf(P("M12 3a9 9 0 1 1 0 18a9 9 0 1 1 0 -18z", 'S'), P("M12 3c-2.4 2.4-3.6 5.4-3.6 9s1.2 6.6 3.6 9c2.4-2.4 3.6-5.4 3.6-9S14.4 5.4 12 3z", 'L'), P("M3.5 9h17M3.5 15h17", 'L')),
        "Reply" to listOf(P("M10 5L4 11l6 6", 'L'), P("M4 11h9.5c3.9 0 6.5 2.6 6.5 7.5", 'L')),
        "Restore" to listOf(P("M4.5 12a7.5 7.5 0 1 0 2.2-5.3", 'L'), P("M5 3.8v3.4h3.4", 'L'), P("M12 8v4.2l2.8 1.8", 'L')),
        "Search" to listOf(P("M10.5 4.0a6.5 6.5 0 1 1 0 13.0a6.5 6.5 0 1 1 0 -13.0z", 'S'), P("M15.5 15.5L20 20", 'L')),
        "Send" to listOf(P("M4 11.4L19.6 4.6c.6-.3 1.2.3.9.9L13.7 21c-.3.6-1.1.6-1.3 0l-2-6.2-6.3-2.1c-.6-.2-.7-1-.1-1.3z", 'S'), P("M10.4 14.8L20 5", 'L')),
        "Settings" to listOf(P("M21.19 12.00 L21.19 12.24 L21.18 12.48 L21.15 12.72 L21.11 12.96 L21.02 13.19 L20.79 13.39 L20.29 13.54 L19.60 13.61 L19.10 13.70 L18.86 13.84 L18.75 14.00 L18.67 14.17 L18.61 14.34 L18.54 14.51 L18.47 14.68 L18.40 14.85 L18.33 15.02 L18.25 15.19 L18.19 15.36 L18.15 15.55 L18.22 15.81 L18.51 16.23 L18.95 16.78 L19.20 17.23 L19.22 17.54 L19.12 17.77 L18.98 17.96 L18.83 18.15 L18.67 18.33 L18.50 18.50 L18.33 18.67 L18.15 18.83 L17.96 18.98 L17.77 19.12 L17.54 19.22 L17.23 19.20 L16.78 18.95 L16.23 18.51 L15.81 18.22 L15.55 18.15 L15.36 18.19 L15.19 18.25 L15.02 18.33 L14.85 18.40 L14.68 18.47 L14.51 18.54 L14.34 18.61 L14.17 18.67 L14.00 18.75 L13.84 18.86 L13.70 19.10 L13.61 19.60 L13.54 20.29 L13.39 20.79 L13.19 21.02 L12.96 21.11 L12.72 21.15 L12.48 21.18 L12.24 21.19 L12.00 21.19 L11.76 21.19 L11.52 21.18 L11.28 21.15 L11.04 21.11 L10.81 21.02 L10.61 20.79 L10.46 20.29 L10.39 19.60 L10.30 19.10 L10.16 18.86 L10.00 18.75 L9.83 18.67 L9.66 18.61 L9.49 18.54 L9.32 18.47 L9.15 18.40 L8.98 18.33 L8.81 18.25 L8.64 18.19 L8.45 18.15 L8.19 18.22 L7.77 18.51 L7.22 18.95 L6.77 19.20 L6.46 19.22 L6.23 19.12 L6.04 18.98 L5.85 18.83 L5.67 18.67 L5.50 18.50 L5.33 18.33 L5.17 18.15 L5.02 17.96 L4.88 17.77 L4.78 17.54 L4.80 17.23 L5.05 16.78 L5.49 16.23 L5.78 15.81 L5.85 15.55 L5.81 15.36 L5.75 15.19 L5.67 15.02 L5.60 14.85 L5.53 14.68 L5.46 14.51 L5.39 14.34 L5.33 14.17 L5.25 14.00 L5.14 13.84 L4.90 13.70 L4.40 13.61 L3.71 13.54 L3.21 13.39 L2.98 13.19 L2.89 12.96 L2.85 12.72 L2.82 12.48 L2.81 12.24 L2.81 12.00 L2.81 11.76 L2.82 11.52 L2.85 11.28 L2.89 11.04 L2.98 10.81 L3.21 10.61 L3.71 10.46 L4.40 10.39 L4.90 10.30 L5.14 10.16 L5.25 10.00 L5.33 9.83 L5.39 9.66 L5.46 9.49 L5.53 9.32 L5.60 9.15 L5.67 8.98 L5.75 8.81 L5.81 8.64 L5.85 8.45 L5.78 8.19 L5.49 7.77 L5.05 7.22 L4.80 6.77 L4.78 6.46 L4.88 6.23 L5.02 6.04 L5.17 5.85 L5.33 5.67 L5.50 5.50 L5.67 5.33 L5.85 5.17 L6.04 5.02 L6.23 4.88 L6.46 4.78 L6.77 4.80 L7.22 5.05 L7.77 5.49 L8.19 5.78 L8.45 5.85 L8.64 5.81 L8.81 5.75 L8.98 5.67 L9.15 5.60 L9.32 5.53 L9.49 5.46 L9.66 5.39 L9.83 5.33 L10.00 5.25 L10.16 5.14 L10.30 4.90 L10.39 4.40 L10.46 3.71 L10.61 3.21 L10.81 2.98 L11.04 2.89 L11.28 2.85 L11.52 2.82 L11.76 2.81 L12.00 2.81 L12.24 2.81 L12.48 2.82 L12.72 2.85 L12.96 2.89 L13.19 2.98 L13.39 3.21 L13.54 3.71 L13.61 4.40 L13.70 4.90 L13.84 5.14 L14.00 5.25 L14.17 5.33 L14.34 5.39 L14.51 5.46 L14.68 5.53 L14.85 5.60 L15.02 5.67 L15.19 5.75 L15.36 5.81 L15.55 5.85 L15.81 5.78 L16.23 5.49 L16.78 5.05 L17.23 4.80 L17.54 4.78 L17.77 4.88 L17.96 5.02 L18.15 5.17 L18.33 5.33 L18.50 5.50 L18.67 5.67 L18.83 5.85 L18.98 6.04 L19.12 6.23 L19.22 6.46 L19.20 6.77 L18.95 7.22 L18.51 7.77 L18.22 8.19 L18.15 8.45 L18.19 8.64 L18.25 8.81 L18.33 8.98 L18.40 9.15 L18.47 9.32 L18.54 9.49 L18.61 9.66 L18.67 9.83 L18.75 10.00 L18.86 10.16 L19.10 10.30 L19.60 10.39 L20.29 10.46 L20.79 10.61 L21.02 10.81 L21.11 11.04 L21.15 11.28 L21.18 11.52 L21.19 11.76z M12 8.9a3.1 3.1 0 1 1 0 6.2a3.1 3.1 0 1 1 0 -6.2z", 'S')),
        "SystemUpdate" to listOf(P("M7.5 2.5h9a2 2 0 0 1 2 2v15a2 2 0 0 1-2 2h-9a2 2 0 0 1-2-2v-15a2 2 0 0 1 2-2z", 'S'), P("M12 7.5v7M9 11.8l3 3 3-3", 'L')),
        "Timer" to listOf(P("M12 5.5a7.75 7.75 0 1 1 0 15.5a7.75 7.75 0 1 1 0 -15.5z", 'S'), P("M12 13.25V9.5M10 2.5h4M18.5 6.5l1.2-1.2", 'L')),
        "Star" to listOf(P("M12.0 2.7 L14.17 9.01 L20.84 9.13 L15.52 13.14 L17.47 19.52 L12.0 15.7 L6.53 19.52 L8.48 13.14 L3.16 9.13 L9.83 9.01 Z", 'S')),
        // "Папка" — классический силуэт папки для раздела папок чатов в настройках.
        // "Гамбургер"-меню — три горизонтальные линии, используется для кнопки меню в углу экрана профиля.
        "Menu" to listOf(P("M4 6.5h16M4 12h16M4 17.5h16", 'L')),
        "Folder" to listOf(P("M3.5 7a1.5 1.5 0 0 1 1.5 -1.5h4l2 2h8a1.5 1.5 0 0 1 1.5 1.5v8a1.5 1.5 0 0 1 -1.5 1.5h-14a1.5 1.5 0 0 1 -1.5 -1.5z", 'S')),
        // "Субтитры" — значок расшифровки голосового сообщения в текст: рамка кадра + две короткие строки текста внутри.
        "Subtitles" to listOf(P("M4 6.5a1.5 1.5 0 0 1 1.5 -1.5h13a1.5 1.5 0 0 1 1.5 1.5v11a1.5 1.5 0 0 1 -1.5 1.5h-13a1.5 1.5 0 0 1 -1.5 -1.5z", 'S'), P("M7 10.5h5M7 14h10M14.5 10.5h2.5", 'L')),
        "Undo" to listOf(P("M9 14L4 9l5-5", 'L'), P("M4 9h10.5a5.5 5.5 0 0 1 0 11H11", 'L')),
        "Videocam" to listOf(P("M4.5 6.5h9a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-9a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z", 'S'), P("M15.5 10.5l4.6-2.6c.6-.3 1.4.1 1.4.8v6.6c0 .7-.8 1.1-1.4.8l-4.6-2.6z", 'S')),
        "VideocamOff" to listOf(P("M4.5 6.5h9a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-9a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z", 'S'), P("M15.5 10.5l4.6-2.6c.6-.3 1.4.1 1.4.8v6.6c0 .7-.8 1.1-1.4.8l-4.6-2.6z", 'S'), P("M3 3l18 18", 'L')),
        "VisibilityOff" to listOf(P("M2.5 12c2-4 5.4-6.5 9.5-6.5s7.5 2.5 9.5 6.5c-2 4-5.4 6.5-9.5 6.5S4.5 16 2.5 12z", 'S'), P("M12 9a3 3 0 1 1 0 6a3 3 0 1 1 0 -6z", 'S'), P("M4 4l16 16", 'L')),
        "VolumeUp" to listOf(P("M4 9.5h3l4.2-3.6c.6-.5 1.6-.1 1.6.8v10.6c0 .9-1 1.3-1.6.8L7 14.5H4a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1z", 'S'), P("M16 9a4 4 0 0 1 0 6M18.5 6.5a7.5 7.5 0 0 1 0 11", 'L')),
        "Wallpaper" to listOf(P("M7 2.5h10a2 2 0 0 1 2 2v15a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2v-15a2 2 0 0 1 2-2z", 'S'), P("M5.5 17.5l3.6-3.6a1 1 0 0 1 1.4 0l1.8 1.8 2.3-2.3a1 1 0 0 1 1.4 0l2.5 2.5", 'L'), P("M14.5 6.0a1.5 1.5 0 1 1 0 3.0a1.5 1.5 0 1 1 0 -3.0z", 'S')),
        "Warning" to listOf(P("M10.3 4.2a2 2 0 0 1 3.4 0l7.6 13.2a2 2 0 0 1-1.7 3H4.4a2 2 0 0 1-1.7-3z", 'S'), P("M12 9.5v4", 'L'), P("M12 15.700000000000001a1.1 1.1 0 1 1 0 2.2a1.1 1.1 0 1 1 0 -2.2z", 'D')),
        "Wifi" to listOf(P("M2.5 9.2a13.5 13.5 0 0 1 19 0M5.7 12.5a9 9 0 0 1 12.6 0M8.9 15.8a4.5 4.5 0 0 1 6.2 0", 'L'), P("M12 18.0a1.3 1.3 0 1 1 0 2.6a1.3 1.3 0 1 1 0 -2.6z", 'D')),
        "WifiTethering" to listOf(P("M12 10.4a1.6 1.6 0 1 1 0 3.2a1.6 1.6 0 1 1 0 -3.2z", 'D'), P("M8.5 15.5a5 5 0 0 1 0-7M15.5 8.5a5 5 0 0 1 0 7M5.6 18.4a9 9 0 0 1 0-12.8M18.4 5.6a9 9 0 0 1 0 12.8", 'L')),
    )
}
