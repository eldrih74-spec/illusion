package com.illusion.messenger.theme

import java.util.Calendar
import kotlin.math.abs

/** Способ движения частиц сезонной темы. */
enum class SeasonalMotion { FALL, RISE, FLY }

/**
 * Одна сезонная/праздничная тема: обычная тема оформления (цвета) + набор частиц
 * и тип их движения для анимации в шапке, чатах и нижнем меню.
 */
data class SeasonalTheme(
    val theme: IllusionTheme,
    val particles: List<String>,
    val motion: SeasonalMotion,
    val rotate: Boolean
)

/** Пять тематических (сезонных) тем с автоматическим включением по дате. */
object SeasonalThemes {
    private fun c(v: Long) = v.toInt()

    val NEW_YEAR = SeasonalTheme(
        theme = IllusionTheme(
            "season_newyear", "Новый год", true,
            c(0xFF0E2A52), c(0xFFFFD36E), c(0xFF0B1D3A), c(0xFF0A1830),
            c(0xFF1E3E66), c(0xFF112238), c(0xFFFFFFFF), c(0xFFA9C4E8), true, icon = "🎄"
        ),
        particles = listOf("❄", "❅", "❆"),
        motion = SeasonalMotion.FALL, rotate = true
    )
    val HALLOWEEN = SeasonalTheme(
        theme = IllusionTheme(
            "season_halloween", "Хеллоуин", true,
            c(0xFF241330), c(0xFFFF9A3D), c(0xFF1A0F22), c(0xFF170C1E),
            c(0xFF4A2A5C), c(0xFF241530), c(0xFFFFFFFF), c(0xFFC7A6D6), true, icon = "🎃"
        ),
        particles = listOf("🦇"),
        motion = SeasonalMotion.FLY, rotate = false
    )
    val EASTER = SeasonalTheme(
        theme = IllusionTheme(
            "season_easter", "Пасха", false,
            c(0xFFF6B8C9), c(0xFF4CAF7D), c(0xFFFDF0E8), c(0xFFFBE5EE),
            c(0xFFBFE3C6), c(0xFFFFFFFF), c(0xFF3A2A33), c(0xFF9C8089), true, icon = "🐣"
        ),
        particles = listOf("🥚", "🐣"),
        motion = SeasonalMotion.FALL, rotate = true
    )
    val WOMENS_DAY = SeasonalTheme(
        theme = IllusionTheme(
            "season_womensday", "Женский день", true,
            c(0xFF5A1430), c(0xFFFF8FB3), c(0xFF3A0F22), c(0xFF32091D),
            c(0xFF7A2048), c(0xFF40142A), c(0xFFFFFFFF), c(0xFFE0A8BC), true, icon = "🌷"
        ),
        particles = listOf("🌸", "🌷", "🌺"),
        motion = SeasonalMotion.FALL, rotate = true
    )
    val MENS_DAY = SeasonalTheme(
        theme = IllusionTheme(
            "season_mensday", "Мужской день", true,
            c(0xFF263420), c(0xFFE0B84A), c(0xFF1B2416), c(0xFF161D12),
            c(0xFF3C4A2E), c(0xFF202B19), c(0xFFFFFFFF), c(0xFFB8C7A8), true, icon = "⭐"
        ),
        particles = listOf("⭐", "✨"),
        motion = SeasonalMotion.RISE, rotate = false
    )

    val all = listOf(NEW_YEAR, HALLOWEEN, EASTER, WOMENS_DAY, MENS_DAY)

    /** Активная сегодня сезонная тема (null — сейчас не сезон ни одной из них). */
    fun activeToday(): SeasonalTheme? {
        val today = Calendar.getInstance()
        today.set(Calendar.HOUR_OF_DAY, 0); today.clear(Calendar.MINUTE)
        today.clear(Calendar.SECOND); today.clear(Calendar.MILLISECOND)
        val month = today.get(Calendar.MONTH) + 1
        val day = today.get(Calendar.DAY_OF_MONTH)
        val md = month * 100 + day

        // Новый год: 25 декабря — 7 января (переход через год)
        if (md >= 1225 || md <= 107) return NEW_YEAR
        // Хеллоуин: 25 октября — 1 ноября
        if (md in 1025..1101) return HALLOWEEN
        // Мужской день: 21–24 февраля
        if (md in 221..224) return MENS_DAY
        // Женский день: 6–9 марта
        if (md in 306..309) return WOMENS_DAY

        // Пасха — православная, дата по годам разная: Юлианский расчёт + перевод в григорианский календарь, окно ±1 день
        val easter = orthodoxEasterGregorian(today.get(Calendar.YEAR))
        val dayDiff = kotlin.math.round((today.timeInMillis - easter.timeInMillis) / 86_400_000.0).toLong()
        if (abs(dayDiff) <= 1) return EASTER

        return null
    }

    /** Дата православной Пасхи для года, уже переведённая в григорианский календарь. */
    private fun orthodoxEasterGregorian(year: Int): Calendar {
        val a = year % 4
        val b = year % 7
        val cc = year % 19
        val d = (19 * cc + 15) % 30
        val e = (2 * a + 4 * b - d + 34) % 7
        val month = (d + e + 114) / 31
        val day = (d + e + 114) % 31 + 1
        val cal = Calendar.getInstance()
        cal.clear()
        cal.set(year, month - 1, day)
        cal.add(Calendar.DAY_OF_MONTH, 13) // юлианская дата -> григорианская (актуально для 1900–2099)
        return cal
    }
}
